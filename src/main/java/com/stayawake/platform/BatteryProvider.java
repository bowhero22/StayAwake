package com.stayawake.platform;

/**
 * OS-native battery status provider. Implementations are package-private;
 * callers obtain an instance via {@link #forCurrentOs()}.
 */
public sealed interface BatteryProvider
		permits WindowsBatteryProvider, MacBatteryProvider, LinuxBatteryProvider, BatteryProvider.Unsupported {

	record BatteryReading(boolean batteryPresent, int levelPercent, boolean acConnected) {
		public static BatteryReading desktop() {
			return new BatteryReading(false, -1, true);
		}
	}

	BatteryReading read();

	static BatteryProvider forCurrentOs() {
		return switch (OSDetector.current()) {
		case WINDOWS -> new WindowsBatteryProvider();
		case MACOS -> new MacBatteryProvider();
		case LINUX -> new LinuxBatteryProvider();
		case OTHER -> Unsupported.INSTANCE;
		};
	}

	final class Unsupported implements BatteryProvider {
		static final Unsupported INSTANCE = new Unsupported();

		private Unsupported() {
		}

		@Override
		public BatteryReading read() {
			return BatteryReading.desktop();
		}
	}
}