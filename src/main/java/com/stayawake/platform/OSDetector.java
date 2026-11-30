package com.stayawake.platform;

import java.util.Locale;

public enum OSDetector {
	WINDOWS, MACOS, LINUX, OTHER;

	private static final OSDetector CURRENT = detect();

	private static OSDetector detect() {
		String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (osName.contains("win")) {
			return WINDOWS;
		}
		if (osName.contains("mac") || osName.contains("darwin")) {
			return MACOS;
		}
		if (osName.contains("nux") || osName.contains("nix") || osName.contains("aix")) {
			return LINUX;
		}
		return OTHER;
	}

	public static OSDetector current() {
		return CURRENT;
	}
}