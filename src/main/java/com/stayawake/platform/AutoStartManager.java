package com.stayawake.platform;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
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

/**
 * Registers or removes StayAwake from OS native startup mechanisms.
 */
public final class AutoStartManager {
	private static final Logger logger = LoggerFactory.getLogger(AutoStartManager.class);

	private static final String APP_ID = "StayAwake";
	private static final String WIN_RUN_KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Run";
	private static final String MAC_PLIST_NAME = "com.stayawake.app.plist";
	private static final String LINUX_DESKTOP_NAME = "stayawake.desktop";

	// (HKEY)(ULONG_PTR)(LONG)0x80000001 on 64-bit Windows
	private static final MemorySegment HKEY_CURRENT_USER = MemorySegment.ofAddress(0xFFFFFFFF80000001L);
	private static final int ERROR_SUCCESS = 0;
	private static final int ERROR_FILE_NOT_FOUND = 2;
	private static final int REG_OPTION_NON_VOLATILE = 0;
	private static final int REG_SZ = 1;
	private static final int KEY_SET_VALUE = 0x0002;

	private static final class WinRegistryBindings {
		private static final MethodHandle REG_CREATE_KEY_EX_W;
		private static final MethodHandle REG_SET_VALUE_EX_W;
		private static final MethodHandle REG_OPEN_KEY_EX_W;
		private static final MethodHandle REG_DELETE_VALUE_W;
		private static final MethodHandle REG_CLOSE_KEY;

		static {
			try {
				Linker linker = Linker.nativeLinker();
				SymbolLookup advapi32 = SymbolLookup.libraryLookup("advapi32", Arena.global());

				REG_CREATE_KEY_EX_W = downcall(linker, advapi32, "RegCreateKeyExW",
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
								ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT,
								ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));

				REG_SET_VALUE_EX_W = downcall(linker, advapi32, "RegSetValueExW",
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
								ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));

				REG_OPEN_KEY_EX_W = downcall(linker, advapi32, "RegOpenKeyExW",
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
								ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));

				REG_DELETE_VALUE_W = downcall(linker, advapi32, "RegDeleteValueW",
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));

				REG_CLOSE_KEY = downcall(linker, advapi32, "RegCloseKey",
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
			} catch (IllegalArgumentException e) {
				throw (UnsatisfiedLinkError) new UnsatisfiedLinkError("Failed to load advapi32").initCause(e);
			}
		}

		private static MethodHandle downcall(Linker linker, SymbolLookup lookup, String name,
				FunctionDescriptor descriptor) {
			MemorySegment symbol = lookup.find(name)
					.orElseThrow(() -> new UnsatisfiedLinkError("Symbol not found: " + name));
			return linker.downcallHandle(symbol, descriptor);
		}

		static int regCreateKeyExW(MemorySegment hKey, MemorySegment subKey, int reserved, MemorySegment lpClass,
				int dwOptions, int samDesired, MemorySegment lpSecurityAttributes, MemorySegment phkResult,
				MemorySegment lpdwDisposition) {
			try {
				return (int) REG_CREATE_KEY_EX_W.invokeExact(hKey, subKey, reserved, lpClass, dwOptions, samDesired,
						lpSecurityAttributes, phkResult, lpdwDisposition);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static int regSetValueExW(MemorySegment hKey, MemorySegment valueName, int reserved, int dwType,
				MemorySegment lpData, int cbData) {
			try {
				return (int) REG_SET_VALUE_EX_W.invokeExact(hKey, valueName, reserved, dwType, lpData, cbData);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static int regOpenKeyExW(MemorySegment hKey, MemorySegment subKey, int ulOptions, int samDesired,
				MemorySegment phkResult) {
			try {
				return (int) REG_OPEN_KEY_EX_W.invokeExact(hKey, subKey, ulOptions, samDesired, phkResult);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static int regDeleteValueW(MemorySegment hKey, MemorySegment valueName) {
			try {
				return (int) REG_DELETE_VALUE_W.invokeExact(hKey, valueName);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static void regCloseKey(MemorySegment hKey) {
			if (hKey == null || hKey.equals(MemorySegment.NULL)) {
				return;
			}
			try {
				int status = (int) REG_CLOSE_KEY.invokeExact(hKey);
				if (status != ERROR_SUCCESS) {
					logger.debug("RegCloseKey returned non-zero status: errorCode={}", status);
				}
			} catch (Throwable t) {
				logger.debug("RegCloseKey failed", t);
			}
		}

		private static RuntimeException propagate(Throwable t) {
			if (t instanceof RuntimeException re) {
				return re;
			}
			if (t instanceof Error err) {
				throw err;
			}
			return new RuntimeException(t);
		}
	}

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
		} catch (Throwable t) {
			logger.error("AutoStart update failed: os={}, enable={}", os, enable, t);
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
			try (Arena arena = Arena.ofConfined()) {
				MemorySegment subKeySeg = arena.allocateFrom(WIN_RUN_KEY, StandardCharsets.UTF_16LE);
				MemorySegment phkResult = arena.allocate(ValueLayout.ADDRESS);

				int openStatus = WinRegistryBindings.regCreateKeyExW(HKEY_CURRENT_USER, subKeySeg, 0,
						MemorySegment.NULL, REG_OPTION_NON_VOLATILE, KEY_SET_VALUE, MemorySegment.NULL, phkResult,
						MemorySegment.NULL);
				if (openStatus != ERROR_SUCCESS) {
					logger.error("Windows RegCreateKeyExW failed: key={}, errorCode={}", WIN_RUN_KEY, openStatus);
					return false;
				}

				MemorySegment hKey = phkResult.get(ValueLayout.ADDRESS, 0L);
				try {
					MemorySegment valueNameSeg = arena.allocateFrom(APP_ID, StandardCharsets.UTF_16LE);
					MemorySegment dataSeg = arena.allocateFrom(command, StandardCharsets.UTF_16LE);

					int setStatus = WinRegistryBindings.regSetValueExW(hKey, valueNameSeg, 0, REG_SZ, dataSeg,
							Math.toIntExact(dataSeg.byteSize()));
					if (setStatus != ERROR_SUCCESS) {
						logger.error("Windows RegSetValueExW failed: key={}, valueName={}, errorCode={}", WIN_RUN_KEY,
								APP_ID, setStatus);
						return false;
					}
				} finally {
					WinRegistryBindings.regCloseKey(hKey);
				}
			}
			logger.info("Windows autostart registered: key={}, command={}", WIN_RUN_KEY, command);
			return true;
		}

		try (Arena arena = Arena.ofConfined()) {
			MemorySegment subKeySeg = arena.allocateFrom(WIN_RUN_KEY, StandardCharsets.UTF_16LE);
			MemorySegment phkResult = arena.allocate(ValueLayout.ADDRESS);

			int openStatus = WinRegistryBindings.regOpenKeyExW(HKEY_CURRENT_USER, subKeySeg, 0, KEY_SET_VALUE,
					phkResult);
			if (openStatus == ERROR_FILE_NOT_FOUND) {
				return true;
			}
			if (openStatus != ERROR_SUCCESS) {
				logger.error("Windows RegOpenKeyExW failed: key={}, errorCode={}", WIN_RUN_KEY, openStatus);
				return false;
			}

			MemorySegment hKey = phkResult.get(ValueLayout.ADDRESS, 0L);
			try {
				MemorySegment valueNameSeg = arena.allocateFrom(APP_ID, StandardCharsets.UTF_16LE);
				int delStatus = WinRegistryBindings.regDeleteValueW(hKey, valueNameSeg);
				if (delStatus == ERROR_SUCCESS) {
					logger.info("Windows autostart removed: key={}", WIN_RUN_KEY);
					return true;
				}
				if (delStatus == ERROR_FILE_NOT_FOUND) {
					return true;
				}
				logger.error("Windows RegDeleteValueW failed: key={}, valueName={}, errorCode={}", WIN_RUN_KEY, APP_ID,
						delStatus);
				return false;
			} finally {
				WinRegistryBindings.regCloseKey(hKey);
			}
		}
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