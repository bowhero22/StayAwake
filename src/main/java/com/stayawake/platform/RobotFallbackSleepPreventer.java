package com.stayawake.platform;

import java.awt.AWTException;
import java.awt.GraphicsConfiguration;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.awt.Robot;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cross-platform fallback using java.awt.Robot subtle mouse nudge every 50
 * seconds, respecting screen edge boundaries.
 */
public final class RobotFallbackSleepPreventer implements SleepPreventer {
	private static final Logger logger = LoggerFactory.getLogger(RobotFallbackSleepPreventer.class);
	private static final long NUDGE_INTERVAL_SEC = 50L;

	private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "robot-fallback-awake");
		t.setDaemon(true);
		return t;
	});

	private Robot robot;
	private ScheduledFuture<?> activeTask;
	private boolean closed = false;

	@Override
	public String getStrategyName() {
		return "CrossPlatform-AWT-Robot-Fallback";
	}

	@Override
	public synchronized void preventSleep() throws AWTException {
		if (closed) {
			return;
		}
		if (activeTask != null && !activeTask.isCancelled()) {
			return;
		}
		if (robot == null) {
			robot = new Robot();
		}
		activeTask = scheduler.scheduleAtFixedRate(this::nudgePointer, NUDGE_INTERVAL_SEC, NUDGE_INTERVAL_SEC,
				TimeUnit.SECONDS);
		logger.debug("Robot fallback scheduled: intervalSec={}", NUDGE_INTERVAL_SEC);
	}

	private void nudgePointer() {
		try {
			PointerInfo info = MouseInfo.getPointerInfo();
			if (info == null) {
				return;
			}
			Point p = info.getLocation();
			int targetX = p.x + 1;
			if (info.getDevice() != null) {
				GraphicsConfiguration gc = info.getDevice().getDefaultConfiguration();
				Rectangle bounds = gc.getBounds();
				if (p.x >= bounds.x + bounds.width - 1) {
					targetX = p.x - 1;
				}
			}
			robot.mouseMove(targetX, p.y);
			robot.mouseMove(p.x, p.y);
			logger.debug("Robot fallback nudge executed: x={}, y={}", p.x, p.y);
		} catch (Throwable t) {
			logger.warn("Robot fallback nudge failed", t);
		}
	}

	@Override
	public synchronized void allowSleep() {
		if (activeTask != null) {
			activeTask.cancel(false);
			activeTask = null;
			logger.debug("Robot fallback stopped");
		}
	}

	@Override
	public synchronized void shutdown() {
		if (closed) {
			return;
		}
		closed = true;
		allowSleep();
		scheduler.shutdownNow();
	}
}