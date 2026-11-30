package com.stayawake.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.stayawake.platform.OSDetector;
import com.stayawake.state.AppState;
import com.stayawake.state.AwakeMode;
import com.stayawake.state.ReactiveStateStore;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.SerialDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Enumerates OS processes and monitors the watched PID + startTime reactively
 * to prevent PID-reuse false positives.
 */
public final class ProcessMonitorService {
	private static final Logger logger = LoggerFactory.getLogger(ProcessMonitorService.class);
	private static final long POLL_INTERVAL_SEC = 2L;

	private record WatchTarget(long pid, Instant startTime) {
	}

	private final ReactiveStateStore stateStore;
	private final SerialDisposable subscription = new SerialDisposable();
	private final AtomicBoolean started = new AtomicBoolean(false);

	public ProcessMonitorService(ReactiveStateStore stateStore) {
		this.stateStore = stateStore;
	}

	public void start() {
		if (!started.compareAndSet(false, true)) {
			return;
		}
		Observable<Optional<WatchTarget>> targetStream = stateStore.stateStream().map(this::extractWatchTarget)
				.distinctUntilChanged();

		subscription.set(targetStream.switchMap(targetOpt -> {
			if (targetOpt.isEmpty()) {
				return Observable.never();
			}
			WatchTarget target = targetOpt.get();
			logger.info("Process watch started: pid={}, startTime={}, pollIntervalSec={}", target.pid(),
					target.startTime(), POLL_INTERVAL_SEC);

			Observable<Long> onExitStream = ProcessHandle.of(target.pid())
					.filter(ph -> matchesStartTime(ph, target.startTime()))
					.<Observable<Long>>map(ph -> Observable.<Long>create(emitter -> {
						ph.onExit().whenComplete((ignored, err) -> {
							if (!emitter.isDisposed()) {
								emitter.onNext(target.pid());
								emitter.onComplete();
							}
						});
					})).orElseGet(() -> Observable.just(target.pid()));

			Observable<Long> pollStream = Observable
					.interval(POLL_INTERVAL_SEC, POLL_INTERVAL_SEC, TimeUnit.SECONDS, Schedulers.io())
					.filter(tick -> !isSameProcessAlive(target.pid(), target.startTime())).map(tick -> target.pid());

			return Observable.merge(onExitStream, pollStream).take(1);
		}).subscribe(exitedPid -> stateStore.onWatchedProcessExited(exitedPid),
				err -> logger.error("Process monitor stream error", err)));

		stateStore.trackDisposable(subscription);
	}

	private Optional<WatchTarget> extractWatchTarget(AppState state) {
		if (state.mode() != AwakeMode.PROCESS_WATCH || state.watchedPid() == null || state.watchedPid() <= 0L) {
			return Optional.empty();
		}
		return Optional.of(new WatchTarget(state.watchedPid(), state.watchedProcessStartTime()));
	}

	public boolean isSameProcessAlive(long pid, Instant expectedStartTime) {
		return ProcessHandle.of(pid).filter(ProcessHandle::isAlive)
				.filter(ph -> matchesStartTime(ph, expectedStartTime)).isPresent();
	}

	private boolean matchesStartTime(ProcessHandle ph, Instant expectedStartTime) {
		if (expectedStartTime == null) {
			return true;
		}
		Instant actual = ph.info().startInstant().orElse(null);
		return actual == null || Objects.equals(actual, expectedStartTime);
	}

	public List<ProcessInfo> listRunningProcesses() {
		long selfPid = ProcessHandle.current().pid();
		return ProcessHandle.allProcesses().filter(ProcessHandle::isAlive).filter(ph -> ph.pid() != selfPid)
				.map(this::toProcessInfo).filter(Optional::isPresent).map(Optional::get)
				.sorted(Comparator.comparing(ProcessInfo::name, String.CASE_INSENSITIVE_ORDER)
						.thenComparingLong(ProcessInfo::pid))
				.toList();
	}

	private Optional<ProcessInfo> toProcessInfo(ProcessHandle handle) {
		ProcessHandle.Info info = handle.info();
		Instant startTime = info.startInstant().orElse(null);

		Optional<String> cmdOpt = info.command();
		if (cmdOpt.isPresent() && !cmdOpt.get().isBlank()) {
			String fullPath = cmdOpt.get();
			return Optional.of(new ProcessInfo(handle.pid(), extractFileName(fullPath), fullPath, startTime));
		}

		Optional<String> cmdLineOpt = info.commandLine();
		if (cmdLineOpt.isPresent() && !cmdLineOpt.get().isBlank()) {
			String cmdLine = cmdLineOpt.get().trim();
			String firstToken = cmdLine.startsWith("\"") && cmdLine.indexOf('"', 1) > 1
					? cmdLine.substring(1, cmdLine.indexOf('"', 1))
					: cmdLine.split("\\s+")[0];
			return Optional.of(new ProcessInfo(handle.pid(), extractFileName(firstToken), cmdLine, startTime));
		}

		if (OSDetector.current() == OSDetector.LINUX) {
			Path commPath = Path.of("/proc", String.valueOf(handle.pid()), "comm");
			if (Files.isRegularFile(commPath)) {
				try {
					String comm = Files.readString(commPath, StandardCharsets.UTF_8).trim();
					if (!comm.isEmpty()) {
						return Optional.of(new ProcessInfo(handle.pid(), comm, "[" + comm + "]", startTime));
					}
				} catch (Exception ignored) {
				}
			}
		}

		return Optional.empty();
	}

	private String extractFileName(String fullPath) {
		try {
			Path fileName = Paths.get(fullPath).getFileName();
			return fileName != null ? fileName.toString() : fullPath;
		} catch (Exception e) {
			return fullPath;
		}
	}

	public void stop() {
		started.set(false);
		subscription.dispose();
	}
}