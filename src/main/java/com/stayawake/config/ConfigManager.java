package com.stayawake.config;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

public final class ConfigManager {
	private static final Logger logger = LoggerFactory.getLogger(ConfigManager.class);

	private final Path configDir;
	private final Path configFile;
	private final ObjectMapper objectMapper;

	public static Path defaultConfigDir() {
		return Paths.get(System.getProperty("user.home"), ".stayawake");
	}

	public ConfigManager() {
		this(defaultConfigDir());
	}

	public ConfigManager(Path configDir) {
		this.configDir = configDir;
		this.configFile = configDir.resolve("config.json");
		this.objectMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
	}

	public synchronized AppConfig load() {
		if (!Files.exists(configFile)) {
			AppConfig defaults = new AppConfig();
			defaults.validateAndNormalize();
			logger.info("Config file absent, initializing defaults: path={}, locale={}, theme={}", configFile,
					defaults.getLocale(), defaults.getTheme());
			save(defaults);
			return defaults;
		}
		try {
			AppConfig loaded = objectMapper.readValue(configFile.toFile(), AppConfig.class);
			if (loaded == null) {
				loaded = new AppConfig();
			}
			loaded.validateAndNormalize();
			logger.info("Config loaded: path={}, locale={}, theme={}, hotkey={}, threshold={}%", configFile,
					loaded.getLocale(), loaded.getTheme(), loaded.getHotkey(), loaded.getBatteryThresholdPercent());
			return loaded;
		} catch (IOException e) {
			logger.error("Config read failed, reverting to defaults: path={}", configFile, e);
			AppConfig fallback = new AppConfig();
			fallback.validateAndNormalize();
			return fallback;
		}
	}

	public synchronized void save(AppConfig config) {
		Path tempFile = null;
		try {
			Files.createDirectories(configDir);
			AppConfig snapshot = config.copy();
			snapshot.validateAndNormalize();

			tempFile = Files.createTempFile(configDir, "config-", ".tmp");
			objectMapper.writeValue(tempFile.toFile(), snapshot);
			try {
				Files.move(tempFile, configFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException ignored) {
				Files.move(tempFile, configFile, StandardCopyOption.REPLACE_EXISTING);
			}
			tempFile = null;

			logger.info("Config persisted: path={}, theme={}, locale={}, hotkey={}, safeguard={}, threshold={}%",
					configFile, snapshot.getTheme(), snapshot.getLocale(), snapshot.getHotkey(),
					snapshot.isBatterySafeguardEnabled(), snapshot.getBatteryThresholdPercent());
		} catch (IOException e) {
			logger.error("Config write failed: path={}", configFile, e);
		} finally {
			if (tempFile != null) {
				try {
					Files.deleteIfExists(tempFile);
				} catch (IOException ignored) {
				}
			}
		}
	}

	public Path getConfigDir() {
		return configDir;
	}

	public Path getConfigFile() {
		return configFile;
	}
}