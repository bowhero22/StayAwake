package com.stayawake.platform;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.stayawake.Main;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.WinReg;

/**
 * Registers or removes StayAwake from OS native startup mechanisms.
 */
public final class AutoStartManager {
	private static final Logger logger = LoggerFactory.getLogger(AutoStartManager.class);

	private static final String APP_ID = "StayAwake";
	private static final String WIN_RUN_KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Run";
	private static final String MAC_PLIST_NAME = "com.stayawake.app.plist";
	private static final String LINUX_DESKTOP_NAME = "stayawake.desktop";

	public boolean setAutoStart(boolean enable) {
		OSDetector os = OSDetector.current();
		try {
			return switch (os) {
			case WINDOWS -> configureWindows(enable);
			case MACOS -> configureMac(enable);
			case LINUX -> configureLinux(enable);
			case OTHER -> {
				logger.warn("AutoStart unsupported on OS: os={}", os);
				yield false;
			}
			};
		} catch (Exception e) {
			logger.error("AutoStart update failed: os={}, enable={}", os, enable, e);
			return false;
		}
	}

	private boolean configureWindows(boolean enable) {
		if (enable) {
			List<String> args = resolveLaunchCommand(true);
			if (args.isEmpty()) {
				return false;
			}
			String command = String.join(" ", args.stream().map(a -> "\"" + a + "\"").toList());
			Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, WIN_RUN_KEY, APP_ID, command);
			logger.info("Windows autostart registered: key={}, command={}", WIN_RUN_KEY, command);
		} else {
			if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, WIN_RUN_KEY, APP_ID)) {
				Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, WIN_RUN_KEY, APP_ID);
				logger.info("Windows autostart removed: key={}", WIN_RUN_KEY);
			}
		}
		return true;
	}

	private boolean configureMac(boolean enable) throws IOException {
		Path launchAgentsDir = Paths.get(System.getProperty("user.home"), "Library", "LaunchAgents");
		Path plistFile = launchAgentsDir.resolve(MAC_PLIST_NAME);
		if (enable) {
			List<String> args = resolveLaunchCommand(false);
			if (args.isEmpty()) {
				return false;
			}
			Files.createDirectories(launchAgentsDir);
			StringBuilder argsXml = new StringBuilder();
			for (String arg : args) {
				argsXml.append("        <string>").append(escapeXml(arg)).append("</string>\n");
			}
			String plistContent = """
					<?xml version="1.0" encoding="UTF-8"?>
					<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
					<plist version="1.0">
					<dict>
					    <key>Label</key>
					    <string>com.stayawake.app</string>
					    <key>ProgramArguments</key>
					    <array>
					%s    </array>
					    <key>RunAtLoad</key>
					    <true/>
					    <key>KeepAlive</key>
					    <false/>
					</dict>
					</plist>
					"""
					.formatted(argsXml.toString());
			Files.writeString(plistFile, plistContent, StandardCharsets.UTF_8);
			logger.info("macOS autostart registered: path={}", plistFile);
		} else {
			if (Files.deleteIfExists(plistFile)) {
				logger.info("macOS autostart removed: path={}", plistFile);
			}
		}
		return true;
	}

	private boolean configureLinux(boolean enable) throws IOException {
		Path autostartDir = resolveLinuxAutostartDir();
		Path desktopFile = autostartDir.resolve(LINUX_DESKTOP_NAME);
		if (enable) {
			List<String> args = resolveLaunchCommand(false);
			if (args.isEmpty()) {
				return false;
			}
			Files.createDirectories(autostartDir);
			String execLine = String.join(" ", args.stream().map(this::quoteDesktopExecArg).toList());
			String content = """
					[Desktop Entry]
					Type=Application
					Name=StayAwake
					Comment=Prevent system sleep from system tray
					Exec=%s
					Terminal=false
					X-GNOME-Autostart-enabled=true
					""".formatted(execLine);
			Files.writeString(desktopFile, content, StandardCharsets.UTF_8);
			logger.info("Linux autostart registered: path={}", desktopFile);
		} else {
			if (Files.deleteIfExists(desktopFile)) {
				logger.info("Linux autostart removed: path={}", desktopFile);
			}
		}
		return true;
	}

	private Path resolveLinuxAutostartDir() {
		String xdgConfig = System.getenv("XDG_CONFIG_HOME");
		if (xdgConfig != null && !xdgConfig.isBlank()) {
			return Paths.get(xdgConfig.trim(), "autostart");
		}
		return Paths.get(System.getProperty("user.home"), ".config", "autostart");
	}

	private List<String> resolveLaunchCommand(boolean preferJavawOnWindows) {
		Optional<String> currentCmdOpt = ProcessHandle.current().info().command();
		if (currentCmdOpt.isPresent()) {
			Path cmdPath = Paths.get(currentCmdOpt.get());
			String fileName = cmdPath.getFileName() != null ? cmdPath.getFileName().toString().toLowerCase(Locale.ROOT)
					: "";
			// Packaged native app launcher (e.g., jpackage StayAwake.exe / StayAwake)
			if (!fileName.isEmpty() && !fileName.startsWith("java")) {
				return List.of(cmdPath.toAbsolutePath().toString());
			}
		}

		Optional<Path> jarOpt = resolveRunningJarPath();
		if (jarOpt.isEmpty()) {
			logger.warn("Refusing to register autostart outside packaged JAR or native binary");
			return List.of();
		}

		String javaExec = resolveJavaExecutable(preferJavawOnWindows);
		List<String> cmd = new ArrayList<>();
		cmd.add(javaExec);
		if (Runtime.version().feature() >= 24) {
			cmd.add("--enable-native-access=ALL-UNNAMED");
		}
		cmd.add("-jar");
		cmd.add(jarOpt.get().toAbsolutePath().toString());
		return cmd;
	}

	private Optional<Path> resolveRunningJarPath() {
		try {
			if (Main.class.getProtectionDomain().getCodeSource() == null) {
				return Optional.empty();
			}
			Path location = Paths.get(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			if (!Files.isRegularFile(location) || !location.toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
				return Optional.empty();
			}
			return Optional.of(location);
		} catch (URISyntaxException | IllegalArgumentException e) {
			logger.warn("Cannot resolve running JAR path", e);
			return Optional.empty();
		}
	}

	private String resolveJavaExecutable(boolean preferJavawOnWindows) {
		String javaHome = System.getProperty("java.home");
		if (javaHome != null && !javaHome.isBlank()) {
			Path binDir = Paths.get(javaHome, "bin");
			if (preferJavawOnWindows) {
				Path javaw = binDir.resolve("javaw.exe");
				if (Files.isRegularFile(javaw)) {
					return javaw.toAbsolutePath().toString();
				}
			}
			Path javaBin = binDir.resolve(OSDetector.current() == OSDetector.WINDOWS ? "java.exe" : "java");
			if (Files.isRegularFile(javaBin)) {
				return javaBin.toAbsolutePath().toString();
			}
		}
		String currentCmd = ProcessHandle.current().info().command().orElse("java");
		if (preferJavawOnWindows && currentCmd.toLowerCase(Locale.ROOT).endsWith("java.exe")) {
			String javaw = currentCmd.substring(0, currentCmd.length() - 8) + "javaw.exe";
			if (Files.exists(Paths.get(javaw))) {
				return javaw;
			}
		}
		return currentCmd;
	}

	private String quoteDesktopExecArg(String arg) {
		String escaped = arg.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("`", "\\`");
		return "\"" + escaped + "\"";
	}

	private String escapeXml(String input) {
		return input.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
				.replace("'", "&apos;");
	}
}