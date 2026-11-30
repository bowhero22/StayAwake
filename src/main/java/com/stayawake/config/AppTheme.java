package com.stayawake.config;

public enum AppTheme {
	LIGHT("FlatLaf Light"), DARK("FlatLaf Dark"), INTELLIJ("FlatLaf IntelliJ"), DARCULA("FlatLaf Darcula");

	private final String displayName;

	AppTheme(String displayName) {
		this.displayName = displayName;
	}

	public String getDisplayName() {
		return displayName;
	}

	@Override
	public String toString() {
		return displayName;
	}
}