package com.stayawake.state;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.stayawake.config.AppConfig;
import com.stayawake.config.AppTheme;
import com.stayawake.config.ConfigManager;
import com.stayawake.i18n.LangManager;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.disposables.SerialDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import io.reactivex.rxjava3.subjects.PublishSubject;
import io.reactivex.rxjava3.subjects.Subject;

/**
 * Single Source of Truth managing all StayAwake state streams declaratively via
 * RxJava 3. State transitions are computed under a narrow lock while stream
 * emissions and disk I/O occur outside the lock to prevent deadlocks.
 */
public final class ReactiveStateStore implements Disposable {
	private static final Logger logger = LoggerFactory.getLogger(ReactiveStateStore.class);

	private final Object stateLock = new Object();
	private final ConfigManager configManager;
	private final LangManager langManager;

	private final BehaviorSubject<AppState> stateSubject;
	private final Subject<AppState> serializedState;
	private final Subject<AppNotification> notificationSubject;

	private final CompositeDisposable disposables = new CompositeDisposable();
	private final SerialDisposable timerDisposable = new SerialDisposable();

	private AppState latestState;
	private long timerDeadlineNanos = 0L;

	public ReactiveStateStore(AppConfig initialConfig, ConfigManager configManager, LangManager langManager) {
		this.configManager = configManager;
		this.langManager = langManager;
		AppState initial = AppState.initial(initialConfig);
		this.latestState = initial;
		this.stateSubject = BehaviorSubject.createDefault(initial);
		this.serializedState = stateSubject.toSerialized();
		this.notificationSubject = PublishSubject.<AppNotification>create().toSerialized();
		this.disposables.add(this.timerDisposable);
	}

	public AppState currentState() {
		synchronized (stateLock) {
			return latestState;
		}
	}

	public Observable<AppState> stateStream() {
		return stateSubject.hide();
	}

	public Observable<Boolean> activeStream() {
		return stateStream().map(AppState::isActive).distinctUntilChanged();
	}

	public Observable<AppTheme> themeStream() {
		return stateStream().map(s -> s.config().getTheme()).distinctUntilChanged();
	}

	public Observable<String> localeStream() {
		return stateStream().map(s -> s.config().getLocale()).distinctUntilChanged();
	}

	public Observable<String> hotkeyStream() {
		return stateStream().map(s -> s.config().getHotkey()).distinctUntilChanged();
	}

	public Observable<Long> watchedPidStream() {
		return stateStream()
				.map(s -> s.mode() == AwakeMode.PROCESS_WATCH && s.watchedPid() != null ? s.watchedPid() : -1L)
				.distinctUntilChanged();
	}

	public Observable<AppNotification> notificationStream() {
		return notificationSubject.hide();
	}

	public void deactivate(String reason) {
		AppState nextToEmit = null;
		synchronized (stateLock) {
			cancelTimerLocked();
			if (!latestState.isActive()) {
				return;
			}
			latestState = latestState.withInactive();
			nextToEmit = latestState;
			logger.info("State changed: mode={}, active={}, remainingSec={}, reason={}", nextToEmit.mode(),
					nextToEmit.isActive(), nextToEmit.remainingSeconds(), reason);
		}
		serializedState.onNext(nextToEmit);
	}

	public void toggleManual(boolean bypassBatteryCheck) {
		AppState nextToEmit = null;
		AppNotification notifyToEmit = null;
		synchronized (stateLock) {
			if (latestState.isActive()) {
				cancelTimerLocked();
				latestState = latestState.withInactive();
				nextToEmit = latestState;
				logger.info("State changed: mode={}, active={}, remainingSec={}, reason=manual_toggle_off",
						nextToEmit.mode(), nextToEmit.isActive(), nextToEmit.remainingSeconds());
			} else if (!bypassBatteryCheck && isBlockedByBattery(latestState)) {
				notifyToEmit = createBatteryBlockedNotification(latestState);
			} else {
				cancelTimerLocked();
				boolean override = bypassBatteryCheck && isLowBatteryUnplugged(latestState);
				latestState = latestState.withToggle(override);
				nextToEmit = latestState;
				logger.info("State changed: mode={}, active={}, batteryOverride={}", nextToEmit.mode(),
						nextToEmit.isActive(), override);
			}
		}
		if (nextToEmit != null) {
			serializedState.onNext(nextToEmit);
		}
		if (notifyToEmit != null) {
			notificationSubject.onNext(notifyToEmit);
		}
	}

	public void startTimerMinutes(int minutes, boolean bypassBatteryCheck) {
		if (minutes <= 0) {
			logger.warn("Invalid timer duration rejected: minutes={}", minutes);
			return;
		}
		AppState nextToEmit = null;
		AppNotification notifyToEmit = null;
		synchronized (stateLock) {
			if (!bypassBatteryCheck && isBlockedByBattery(latestState)) {
				notifyToEmit = createBatteryBlockedNotification(latestState);
			} else {
				cancelTimerLocked();
				long totalSeconds = minutes * 60L;
				timerDeadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(totalSeconds);
				boolean override = bypassBatteryCheck && isLowBatteryUnplugged(latestState);
				latestState = latestState.withTimer(totalSeconds, override);
				nextToEmit = latestState;
				logger.info("State changed: mode={}, active={}, remainingSec={}, batteryOverride={}", nextToEmit.mode(),
						nextToEmit.isActive(), nextToEmit.remainingSeconds(), override);

				Disposable countdown = Observable.interval(1, 1, TimeUnit.SECONDS, Schedulers.computation())
						.subscribe(tick -> onTimerTick(), err -> logger.error("Timer stream failure", err));
				timerDisposable.set(countdown);
			}
		}
		if (nextToEmit != null) {
			serializedState.onNext(nextToEmit);
		}
		if (notifyToEmit != null) {
			notificationSubject.onNext(notifyToEmit);
		}
	}

	private void onTimerTick() {
		AppState nextToEmit = null;
		AppNotification notifyToEmit = null;
		synchronized (stateLock) {
			if (latestState.mode() != AwakeMode.TIMER) {
				cancelTimerLocked();
				return;
			}
			long remainingNanos = timerDeadlineNanos - System.nanoTime();
			long nextRemaining = remainingNanos <= 0L ? 0L : (remainingNanos + 999_999_999L) / 1_000_000_000L;
			if (nextRemaining <= 0L) {
				cancelTimerLocked();
				latestState = latestState.withInactive();
				nextToEmit = latestState;
				logger.info("State changed: mode={}, active={}, remainingSec={}, reason=timer_expired",
						nextToEmit.mode(), nextToEmit.isActive(), nextToEmit.remainingSeconds());
				notifyToEmit = AppNotification.info("notify.timer.expired.title", "notify.timer.expired.body");
			} else if (nextRemaining != latestState.remainingSeconds()) {
				latestState = latestState.withTimer(nextRemaining, latestState.batteryWarningOverridden());
				nextToEmit = latestState;
			}
		}
		if (nextToEmit != null) {
			serializedState.onNext(nextToEmit);
		}
		if (notifyToEmit != null) {
			notificationSubject.onNext(notifyToEmit);
		}
	}

	public void startProcessWatch(long pid, String processName, Instant startTime, boolean bypassBatteryCheck) {
		AppState nextToEmit = null;
		AppNotification notifyToEmit = null;
		synchronized (stateLock) {
			if (!bypassBatteryCheck && isBlockedByBattery(latestState)) {
				notifyToEmit = createBatteryBlockedNotification(latestState);
			} else {
				cancelTimerLocked();
				boolean override = bypassBatteryCheck && isLowBatteryUnplugged(latestState);
				latestState = latestState.withProcessWatch(pid, processName, startTime, override);
				nextToEmit = latestState;
				logger.info("State changed: mode={}, active={}, pid={}, processName={}, batteryOverride={}",
						nextToEmit.mode(), nextToEmit.isActive(), pid, processName, override);
			}
		}
		if (nextToEmit != null) {
			serializedState.onNext(nextToEmit);
		}
		if (notifyToEmit != null) {
			notificationSubject.onNext(notifyToEmit);
		}
	}

	public void onWatchedProcessExited(long pid) {
		AppState nextToEmit = null;
		AppNotification notifyToEmit = null;
		synchronized (stateLock) {
			if (latestState.mode() == AwakeMode.PROCESS_WATCH && Objects.equals(latestState.watchedPid(), pid)) {
				String name = latestState.watchedProcessName() != null ? latestState.watchedProcessName() : "unknown";
				latestState = latestState.withInactive();
				nextToEmit = latestState;
				logger.info("State changed: mode={}, active={}, reason=process_exited, pid={}, processName={}",
						nextToEmit.mode(), nextToEmit.isActive(), pid, name);
				notifyToEmit = AppNotification.info("notify.process.exited.title", "notify.process.exited.body", name,
						String.valueOf(pid));
			}
		}
		if (nextToEmit != null) {
			serializedState.onNext(nextToEmit);
		}
		if (notifyToEmit != null) {
			notificationSubject.onNext(notifyToEmit);
		}
	}

	public void updateBatteryState(BatteryState newBattery) {
		AppState nextToEmit = null;
		AppNotification notifyToEmit = null;
		synchronized (stateLock) {
			AppConfig cfg = latestState.config();
			boolean stillLowUnplugged = newBattery.isBelowThresholdUnplugged(cfg.getBatteryThresholdPercent());
			boolean clearOverride = !stillLowUnplugged;
			AppState updated = latestState.withBattery(newBattery, clearOverride);

			boolean shouldSafeguard = cfg.isBatterySafeguardEnabled() && updated.isActive()
					&& !updated.batteryWarningOverridden() && stillLowUnplugged;

			if (shouldSafeguard) {
				cancelTimerLocked();
				latestState = updated.withInactive();
				nextToEmit = latestState;
				logger.warn("Battery safeguard triggered: level={}%, threshold={}%, acConnected={}",
						newBattery.levelPercent(), cfg.getBatteryThresholdPercent(), newBattery.acConnected());
				notifyToEmit = AppNotification.warning("notify.battery.safeguard.title",
						"notify.battery.safeguard.body", newBattery.levelPercent(), cfg.getBatteryThresholdPercent());
			} else if (!Objects.equals(latestState, updated)) {
				latestState = updated;
				nextToEmit = latestState;
			}
		}
		if (nextToEmit != null) {
			serializedState.onNext(nextToEmit);
		}
		if (notifyToEmit != null) {
			notificationSubject.onNext(notifyToEmit);
		}
	}

	public void updateConfig(AppConfig updatedConfig) {
		updatedConfig.validateAndNormalize();
		AppConfig snapshot = updatedConfig.copy();
		AppState nextToEmit;
		synchronized (stateLock) {
			String prevLocale = latestState.config().getLocale();
			if (!Objects.equals(prevLocale, snapshot.getLocale())) {
				langManager.setLocale(snapshot.getLocale());
			}
			latestState = latestState.withConfig(snapshot);
			nextToEmit = latestState;
		}
		logger.info("Config updated in store: theme={}, locale={}, hotkey={}, safeguard={}, threshold={}%",
				snapshot.getTheme(), snapshot.getLocale(), snapshot.getHotkey(), snapshot.isBatterySafeguardEnabled(),
				snapshot.getBatteryThresholdPercent());

		serializedState.onNext(nextToEmit);
		Schedulers.io().scheduleDirect(() -> configManager.save(snapshot));

		// Immediately evaluate safeguard if threshold was raised above current battery
		// level
		updateBatteryState(nextToEmit.batteryState());
	}

	public void notifyBatteryBlocked() {
		AppNotification notifyToEmit;
		synchronized (stateLock) {
			notifyToEmit = createBatteryBlockedNotification(latestState);
		}
		notificationSubject.onNext(notifyToEmit);
	}

	public boolean requiresLowBatteryConfirmation() {
		AppState current = currentState();
		AppConfig cfg = current.config();
		return cfg.isBatterySafeguardEnabled() && !cfg.isBlockReactivationBelowThreshold()
				&& isLowBatteryUnplugged(current);
	}

	public boolean isBlockedByBattery(AppState state) {
		AppConfig cfg = state.config();
		return cfg.isBatterySafeguardEnabled() && cfg.isBlockReactivationBelowThreshold()
				&& isLowBatteryUnplugged(state);
	}

	private boolean isLowBatteryUnplugged(AppState state) {
		return state.batteryState().isBelowThresholdUnplugged(state.config().getBatteryThresholdPercent());
	}

	private AppNotification createBatteryBlockedNotification(AppState state) {
		BatteryState bs = state.batteryState();
		int threshold = state.config().getBatteryThresholdPercent();
		logger.warn("Manual activation blocked by battery safeguard: level={}%, threshold={}%, acConnected={}",
				bs.levelPercent(), threshold, bs.acConnected());
		return AppNotification.warning("notify.battery.blocked.title", "notify.battery.blocked.body", bs.levelPercent(),
				threshold);
	}

	private void cancelTimerLocked() {
		timerDeadlineNanos = 0L;
		timerDisposable.set(Disposable.empty());
	}

	public void trackDisposable(Disposable d) {
		disposables.add(d);
	}

	@Override
	public void dispose() {
		synchronized (stateLock) {
			timerDeadlineNanos = 0L;
		}
		disposables.dispose();
	}

	@Override
	public boolean isDisposed() {
		return disposables.isDisposed();
	}
}