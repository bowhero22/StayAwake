package com.stayawake.platform;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Linux native battery detector reading the kernel sysfs ABI
 * (/sys/class/power_supply). Filters out peripheral batteries (scope=Device)
 * and absent entries (present=0).
 */
final class LinuxBatteryProvider implements BatteryProvider {
	private static final Logger logger = LoggerFactory.getLogger(LinuxBatteryProvider.class);
	private static final Path DEFAULT_POWER_SUPPLY_DIR = Path.of("/sys/class/power_supply");

	private final Path powerSupplyDir;

	LinuxBatteryProvider() {
		this(DEFAULT_POWER_SUPPLY_DIR);
	}

	LinuxBatteryProvider(Path powerSupplyDir) {
		this.powerSupplyDir = powerSupplyDir;
	}

	@Override
	public BatteryReading read() {
		if (!Files.isDirectory(powerSupplyDir)) {
			return BatteryReading.desktop();
		}

		int batteryCount = 0;
		double weightedCapacitySum = 0.0;
		double weightSum = 0.0;
		boolean externalPowerOnline = false;
		boolean anyChargingOrFull = false;

		try (DirectoryStream<Path> entries = Files.newDirectoryStream(powerSupplyDir)) {
			for (Path entry : entries) {
				String scope = readTrimmed(entry.resolve("scope"));
				if ("Device".equalsIgnoreCase(scope)) {
					continue;
				}

				String type = readTrimmed(entry.resolve("type"));
				if ("Mains".equalsIgnoreCase(type) || "USB".equalsIgnoreCase(type)) {
					if ("1".equals(readTrimmed(entry.resolve("online")))) {
						externalPowerOnline = true;
					}
					continue;
				}
				if (!"Battery".equalsIgnoreCase(type)) {
					continue;
				}
				if ("0".equals(readTrimmed(entry.resolve("present")))) {
					continue;
				}

				BatteryCellSample sample = readBatterySample(entry);
				if (sample == null) {
					continue;
				}
				batteryCount++;
				weightedCapacitySum += sample.percent() * sample.weight();
				weightSum += sample.weight();

				String status = readTrimmed(entry.resolve("status"));
				if ("Charging".equalsIgnoreCase(status) || "Full".equalsIgnoreCase(status)) {
					anyChargingOrFull = true;
				}
			}
		} catch (IOException e) {
			logger.warn("Failed to scan {}, assuming AC desktop", powerSupplyDir, e);
			return BatteryReading.desktop();
		}

		if (batteryCount == 0 || weightSum <= 0.0) {
			return BatteryReading.desktop();
		}
		int avgLevel = (int) Math.round(weightedCapacitySum / weightSum);
		return new BatteryReading(true, Math.clamp(avgLevel, 0, 100), externalPowerOnline || anyChargingOrFull);
	}

	private record BatteryCellSample(int percent, double weight) {
	}

	private static BatteryCellSample readBatterySample(Path batteryDir) {
		Long now = readLong(batteryDir.resolve("energy_now"));
		Long full = readLong(batteryDir.resolve("energy_full"));
		if (now == null || full == null) {
			now = readLong(batteryDir.resolve("charge_now"));
			full = readLong(batteryDir.resolve("charge_full"));
		}

		double weight = (full != null && full > 0) ? full.doubleValue() : 1.0;

		String raw = readTrimmed(batteryDir.resolve("capacity"));
		if (raw != null) {
			try {
				int pct = Math.clamp(Integer.parseInt(raw), 0, 100);
				return new BatteryCellSample(pct, weight);
			} catch (NumberFormatException ignored) {
			}
		}
		if (now != null && full != null && full > 0) {
			int pct = Math.clamp((int) Math.round((now * 100.0) / full), 0, 100);
			return new BatteryCellSample(pct, weight);
		}
		return null;
	}

	private static String readTrimmed(Path path) {
		if (!Files.isRegularFile(path)) {
			return null;
		}
		try {
			return Files.readString(path, StandardCharsets.UTF_8).trim();
		} catch (IOException e) {
			return null;
		}
	}

	private static Long readLong(Path path) {
		String raw = readTrimmed(path);
		if (raw == null) {
			return null;
		}
		try {
			return Long.parseLong(raw);
		} catch (NumberFormatException e) {
			return null;
		}
	}
}