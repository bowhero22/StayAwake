package com.stayawake.service;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.stayawake.platform.BatteryProvider;
import com.stayawake.state.BatteryState;
import com.stayawake.state.ReactiveStateStore;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.SerialDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Periodically polls battery telemetry via OS-native BatteryProvider on an IO
 * RxJava stream.
 */
public final class BatteryMonitorService {
	private static final Logger logger = LoggerFactory.getLogger(BatteryMonitorService.class);
	private static final long POLL_INTERVAL_SEC = 15L;

	private final BatteryProvider batteryProvider;
	private final ReactiveStateStore stateStore;
	private final SerialDisposable subscription = new SerialDisposable();
	private final AtomicBoolean started = new AtomicBoolean(false);

	public BatteryMonitorService(ReactiveStateStore stateStore) {
		this(stateStore, BatteryProvider.forCurrentOs());
	}

	BatteryMonitorService(ReactiveStateStore stateStore, BatteryProvider batteryProvider) {
		this.stateStore = stateStore;
		this.batteryProvider = batteryProvider;
	}

	public void start() {
		if (!started.compareAndSet(false, true)) {
			return;
		}
		BatteryState initial = readBatteryState();
		stateStore.updateBatteryState(initial);
		logger.info("BatteryMonitorService started: batteryPresent={}, level={}%, acConnected={}, intervalSec={}",
				initial.batteryPresent(), initial.levelPercent(), initial.acConnected(), POLL_INTERVAL_SEC);

		subscription.set(Observable.interval(POLL_INTERVAL_SEC, POLL_INTERVAL_SEC, TimeUnit.SECONDS, Schedulers.io())
				.map(tick -> readBatteryState()).subscribe(state -> {
					logger.debug("Battery poll: present={}, level={}%, acConnected={}", state.batteryPresent(),
							state.levelPercent(), state.acConnected());
					stateStore.updateBatteryState(state);
				}, err -> logger.error("Battery polling stream error", err)));
		stateStore.trackDisposable(subscription);
	}

	private BatteryState readBatteryState() {
		try {
			BatteryProvider.BatteryReading reading = batteryProvider.read();
			if (!reading.batteryPresent()) {
				return BatteryState.noBattery();
			}
			int percent = Math.clamp(reading.levelPercent(), 0, 100);
			return new BatteryState(true, percent, reading.acConnected());
		} catch (Throwable t) {
			logger.warn("Native battery query failed, assuming no battery", t);
			return BatteryState.noBattery();
		}
	}

	public void stop() {
		started.set(false);
		subscription.dispose();
	}
}