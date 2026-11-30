package com.stayawake.platform;

public interface SleepPreventer {
	String getStrategyName();

	void preventSleep() throws Exception;

	void allowSleep();

	default void shutdown() {
		allowSleep();
	}
}