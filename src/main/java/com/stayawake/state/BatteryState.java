package com.stayawake.state;

public record BatteryState(boolean batteryPresent, int levelPercent, boolean acConnected) {
	public static BatteryState noBattery() {
		return new BatteryState(false, 100, true);
	}

	public boolean isBelowThresholdUnplugged(int thresholdPercent) {
		return batteryPresent && !acConnected && levelPercent <= thresholdPercent;
	}
}