package com.stayawake.platform;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Windows native implementation using Kernel32.SetThreadExecutionState via FFM.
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

	private static final class NativeBindings {
		private static final MethodHandle SET_THREAD_EXECUTION_STATE;

		static {
			try {
				SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
				MemorySegment symbol = kernel32.find("SetThreadExecutionState")
						.orElseThrow(() -> new UnsatisfiedLinkError("Symbol not found: SetThreadExecutionState"));
				SET_THREAD_EXECUTION_STATE = Linker.nativeLinker().downcallHandle(symbol,
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
			} catch (IllegalArgumentException e) {
				throw (UnsatisfiedLinkError) new UnsatisfiedLinkError("Failed to load kernel32").initCause(e);
			}
		}

		static int setThreadExecutionState(int esFlags) {
			try {
				return (int) SET_THREAD_EXECUTION_STATE.invokeExact(esFlags);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		private static RuntimeException propagate(Throwable t) {
			if (t instanceof RuntimeException re) {
				return re;
			}
			if (t instanceof Error err) {
				throw err;
			}
			return new RuntimeException(t);
		}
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
		} catch (Throwable t) {
			logger.error("Windows execution state restore failed: strategy={}", getStrategyName(), t);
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
			return nativeThread.submit(() -> NativeBindings.setThreadExecutionState(flags)).get();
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