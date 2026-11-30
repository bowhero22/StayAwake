package com.stayawake.config;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.stayawake.i18n.LangManager;
import com.stayawake.service.HotkeySpec;

@JsonIgnoreProperties(ignoreUnknown = true)
public class AppConfig {
	private AppTheme theme = AppTheme.DARK;
	private String locale = LangManager.detectDefaultLocale();
	private String hotkey = "CTRL+ALT+S";
	private boolean autoStart = false;
	private int defaultTimerMinutes = 60;
	private boolean batterySafeguardEnabled = true;
	private int batteryThresholdPercent = 20;
	private boolean blockReactivationBelowThreshold = false;

	public AppConfig() {
	}

	public AppConfig copy() {
		AppConfig c = new AppConfig();
		c.theme = this.theme;
		c.locale = this.locale;
		c.hotkey = this.hotkey;
		c.autoStart = this.autoStart;
		c.defaultTimerMinutes = this.defaultTimerMinutes;
		c.batterySafeguardEnabled = this.batterySafeguardEnabled;
		c.batteryThresholdPercent = this.batteryThresholdPercent;
		c.blockReactivationBelowThreshold = this.blockReactivationBelowThreshold;
		return c;
	}

	public void validateAndNormalize() {
		if (theme == null) {
			theme = AppTheme.DARK;
		}
		if (locale == null || locale.isBlank()) {
			locale = LangManager.detectDefaultLocale();
		}
		hotkey = HotkeySpec.parse(hotkey).format();
		if (defaultTimerMinutes < 1 || defaultTimerMinutes > 1440) {
			defaultTimerMinutes = 60;
		}
		if (batteryThresholdPercent < 5 || batteryThresholdPercent > 50) {
			batteryThresholdPercent = 20;
		}
	}

	public AppTheme getTheme() {
		return theme;
	}

	public void setTheme(AppTheme theme) {
		this.theme = theme;
	}

	public String getLocale() {
		return locale;
	}

	public void setLocale(String locale) {
		this.locale = locale;
	}

	public String getHotkey() {
		return hotkey;
	}

	public void setHotkey(String hotkey) {
		this.hotkey = hotkey;
	}

	public boolean isAutoStart() {
		return autoStart;
	}

	public void setAutoStart(boolean autoStart) {
		this.autoStart = autoStart;
	}

	public int getDefaultTimerMinutes() {
		return defaultTimerMinutes;
	}

	public void setDefaultTimerMinutes(int defaultTimerMinutes) {
		this.defaultTimerMinutes = defaultTimerMinutes;
	}

	public boolean isBatterySafeguardEnabled() {
		return batterySafeguardEnabled;
	}

	public void setBatterySafeguardEnabled(boolean batterySafeguardEnabled) {
		this.batterySafeguardEnabled = batterySafeguardEnabled;
	}

	public int getBatteryThresholdPercent() {
		return batteryThresholdPercent;
	}

	public void setBatteryThresholdPercent(int batteryThresholdPercent) {
		this.batteryThresholdPercent = batteryThresholdPercent;
	}

	public boolean isBlockReactivationBelowThreshold() {
		return blockReactivationBelowThreshold;
	}

	public void setBlockReactivationBelowThreshold(boolean blockReactivationBelowThreshold) {
		this.blockReactivationBelowThreshold = blockReactivationBelowThreshold;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o)
			return true;
		if (!(o instanceof AppConfig that))
			return false;
		return autoStart == that.autoStart && defaultTimerMinutes == that.defaultTimerMinutes
				&& batterySafeguardEnabled == that.batterySafeguardEnabled
				&& batteryThresholdPercent == that.batteryThresholdPercent
				&& blockReactivationBelowThreshold == that.blockReactivationBelowThreshold && theme == that.theme
				&& Objects.equals(locale, that.locale) && Objects.equals(hotkey, that.hotkey);
	}

	@Override
	public int hashCode() {
		return Objects.hash(theme, locale, hotkey, autoStart, defaultTimerMinutes, batterySafeguardEnabled,
				batteryThresholdPercent, blockReactivationBelowThreshold);
	}
}