package com.stayawake.state;

import java.time.Instant;

import com.stayawake.config.AppConfig;

public record AppState(AwakeMode mode, long remainingSeconds, Long watchedPid, String watchedProcessName,
		Instant watchedProcessStartTime, boolean batteryWarningOverridden, BatteryState batteryState,
		AppConfig config) {

	public boolean isActive() {
		return mode != AwakeMode.INACTIVE;
	}

	public static AppState initial(AppConfig config) {
		return new AppState(AwakeMode.INACTIVE, 0L, null, null, null, false, BatteryState.noBattery(), config.copy());
	}

	public AppState withInactive() {
		return new AppState(AwakeMode.INACTIVE, 0L, null, null, null, false, batteryState, config);
	}

	public AppState withToggle(boolean batteryWarningOverridden) {
		return new AppState(AwakeMode.TOGGLE, 0L, null, null, null, batteryWarningOverridden, batteryState, config);
	}

	public AppState withTimer(long remainingSeconds, boolean batteryWarningOverridden) {
		return new AppState(AwakeMode.TIMER, Math.max(0L, remainingSeconds), null, null, null, batteryWarningOverridden,
				batteryState, config);
	}

	public AppState withProcessWatch(long pid, String processName, Instant startTime,
			boolean batteryWarningOverridden) {
		return new AppState(AwakeMode.PROCESS_WATCH, 0L, pid, processName, startTime, batteryWarningOverridden,
				batteryState, config);
	}

	public AppState withBattery(BatteryState newBattery, boolean clearOverride) {
		boolean override = clearOverride ? false : this.batteryWarningOverridden;
		return new AppState(mode, remainingSeconds, watchedPid, watchedProcessName, watchedProcessStartTime, override,
				newBattery, config);
	}

	public AppState withConfig(AppConfig newConfig) {
		return new AppState(mode, remainingSeconds, watchedPid, watchedProcessName, watchedProcessStartTime,
				batteryWarningOverridden, batteryState, newConfig.copy());
	}
}