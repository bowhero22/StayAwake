package com.stayawake.platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Coordinates OS-specific primary SleepPreventer with automatic fallback on
 * native errors and strict shutdown locking.
 */
public final class SleepPreventerManager {
	private static final Logger logger = LoggerFactory.getLogger(SleepPreventerManager.class);

	private final OSDetector os;
	private final SleepPreventer primary;
	private final SleepPreventer fallback;
	private SleepPreventer activeStrategy;
	private boolean primaryBroken = false;
	private boolean closed = false;

	public SleepPreventerManager() {
		this.os = OSDetector.current();
		this.fallback = new RobotFallbackSleepPreventer();
		this.primary = switch (os) {
		case WINDOWS -> new WindowsSleepPreventer();
		case MACOS -> new MacSleepPreventer();
		case LINUX -> new LinuxSleepPreventer();
		case OTHER -> fallback;
		};
		logger.info("SleepPreventerManager initialized: os={}, primaryStrategy={}", os, primary.getStrategyName());
	}

	public synchronized void applyActiveState(boolean active) {
		if (closed) {
			return;
		}
		if (active) {
			enableInhibit();
		} else {
			disableInhibit();
		}
	}

	private synchronized void enableInhibit() {
		if (closed || activeStrategy != null) {
			return;
		}
		if (primaryBroken) {
			activateFallback();
			return;
		}
		try {
			primary.preventSleep();
			activeStrategy = primary;
			logger.info("Sleep inhibition enabled: os={}, strategy={}", os, primary.getStrategyName());
		} catch (Throwable primaryError) {
			if (primaryError instanceof LinkageError) {
				primaryBroken = true;
				logger.error("Native library linkage failed permanently, locking fallback: os={}, strategy={}", os,
						primary.getStrategyName(), primaryError);
			} else {
				logger.error("Native inhibit failed: os={}, strategy={}", os, primary.getStrategyName(), primaryError);
			}
			activateFallback();
		}
	}

	private void activateFallback() {
		if (closed) {
			return;
		}
		try {
			fallback.preventSleep();
			activeStrategy = fallback;
			logger.info("Fallback sleep inhibition enabled: os={}, strategy={}", os, fallback.getStrategyName());
		} catch (Throwable fallbackError) {
			activeStrategy = null;
			logger.error("Fallback inhibit also failed: os={}, strategy={}", os, fallback.getStrategyName(),
					fallbackError);
		}
	}

	public synchronized void disableInhibit() {
		SleepPreventer current = activeStrategy;
		activeStrategy = null;
		if (current != null) {
			current.allowSleep();
			logger.info("Sleep inhibition disabled: os={}, strategy={}", os, current.getStrategyName());
		}
	}

	public synchronized void shutdown() {
		if (closed) {
			return;
		}
		closed = true;
		disableInhibit();
		primary.shutdown();
		if (fallback != primary) {
			fallback.shutdown();
		}
		logger.info("SleepPreventerManager shutdown complete: os={}", os);
	}
}