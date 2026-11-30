package com.stayawake.platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;

/**
 * Windows native battery detector using Kernel32.GetSystemPowerStatus.
 */
final class WindowsBatteryProvider implements BatteryProvider {
	private static final Logger logger = LoggerFactory.getLogger(WindowsBatteryProvider.class);

	private static final long SYSTEM_POWER_STATUS_SIZE = 12L;
	private static final long OFFSET_AC_LINE_STATUS = 0L;
	private static final long OFFSET_BATTERY_FLAG = 1L;
	private static final long OFFSET_BATTERY_LIFE_PERCENT = 2L;

	private static final int AC_LINE_OFFLINE = 0;
	private static final int BATTERY_FLAG_NO_SYSTEM_BATTERY = 0x80;
	private static final int BATTERY_FLAG_UNKNOWN = 0xFF;
	private static final int BATTERY_PERCENTAGE_UNKNOWN = 0xFF;

	private interface Kernel32 extends StdCallLibrary {
		Kernel32 INSTANCE = Native.load("kernel32", Kernel32.class);

		boolean GetSystemPowerStatus(Pointer lpSystemPowerStatus);
	}

	@Override
	public BatteryReading read() {
		try {
			Memory buf = new Memory(SYSTEM_POWER_STATUS_SIZE);
			buf.clear();
			if (!Kernel32.INSTANCE.GetSystemPowerStatus(buf)) {
				logger.warn("GetSystemPowerStatus failed: lastError={}", Native.getLastError());
				return BatteryReading.desktop();
			}

			int acLine = buf.getByte(OFFSET_AC_LINE_STATUS) & 0xFF;
			int flag = buf.getByte(OFFSET_BATTERY_FLAG) & 0xFF;
			int percent = buf.getByte(OFFSET_BATTERY_LIFE_PERCENT) & 0xFF;

			boolean noBattery = (flag & BATTERY_FLAG_NO_SYSTEM_BATTERY) != 0 || flag == BATTERY_FLAG_UNKNOWN
					|| percent == BATTERY_PERCENTAGE_UNKNOWN || percent > 100;
			if (noBattery) {
				return BatteryReading.desktop();
			}

			boolean acConnected = (acLine != AC_LINE_OFFLINE);
			return new BatteryReading(true, percent, acConnected);
		} catch (Throwable t) {
			logger.warn("Windows native battery check failed, assuming AC desktop", t);
			return BatteryReading.desktop();
		}
	}
}