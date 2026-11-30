package com.stayawake.platform;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.sun.jna.Native;
import com.sun.jna.win32.StdCallLibrary;

/**
 * Windows native implementation using Kernel32.SetThreadExecutionState.
 * Executes all calls on a single dedicated thread because Windows binds
 * ES_CONTINUOUS per thread.
 */
public final class WindowsSleepPreventer implements SleepPreventer {
	private static final Logger logger = LoggerFactory.getLogger(WindowsSleepPreventer.class);

	private static final int ES_CONTINUOUS = 0x80000000;
	private static final int ES_SYSTEM_REQUIRED = 0x00000001;
	private static final int ES_DISPLAY_REQUIRED = 0x00000002;

	private final ExecutorService nativeThread = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "win-execution-state");
		t.setDaemon(true);
		return t;
	});

	private boolean active = false;
	private boolean closed = false;

	private interface Kernel32ExecutionState extends StdCallLibrary {
		Kernel32ExecutionState INSTANCE = Native.load("kernel32", Kernel32ExecutionState.class);

		int SetThreadExecutionState(int esFlags);
	}

	@Override
	public String getStrategyName() {
		return "Windows-Kernel32-SetThreadExecutionState";
	}

	@Override
	public synchronized void preventSleep() throws Exception {
		if (closed || active) {
			return;
		}
		int flags = ES_CONTINUOUS | ES_SYSTEM_REQUIRED | ES_DISPLAY_REQUIRED;
		int prevState = invokeOnDedicatedThread(flags);
		if (prevState == 0) {
			throw new IllegalStateException("SetThreadExecutionState returned 0 (failure)");
		}
		active = true;
		logger.debug("Windows execution state set: flags=0x{}, previousState=0x{}", Integer.toHexString(flags),
				Integer.toHexString(prevState));
	}

	@Override
	public synchronized void allowSleep() {
		if (!active) {
			return;
		}
		active = false;
		if (nativeThread.isShutdown()) {
			return;
		}
		try {
			int prevState = invokeOnDedicatedThread(ES_CONTINUOUS);
			logger.debug("Windows execution state restored: flags=0x{}, previousState=0x{}",
					Integer.toHexString(ES_CONTINUOUS), Integer.toHexString(prevState));
		} catch (Exception e) {
			logger.error("Windows execution state restore failed: strategy={}", getStrategyName(), e);
		}
	}

	@Override
	public synchronized void shutdown() {
		if (closed) {
			return;
		}
		allowSleep();
		closed = true;
		nativeThread.shutdown();
		try {
			if (!nativeThread.awaitTermination(2, TimeUnit.SECONDS)) {
				nativeThread.shutdownNow();
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			nativeThread.shutdownNow();
		}
	}

	private int invokeOnDedicatedThread(int flags) throws Exception {
		try {
			return nativeThread.submit(() -> Kernel32ExecutionState.INSTANCE.SetThreadExecutionState(flags)).get();
		} catch (ExecutionException e) {
			Throwable cause = e.getCause();
			if (cause instanceof Exception ex) {
				throw ex;
			}
			if (cause instanceof Error err) {
				throw err;
			}
			throw new RuntimeException(cause);
		}
	}
}