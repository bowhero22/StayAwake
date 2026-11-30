package com.stayawake;

import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.stayawake.config.AppConfig;
import com.stayawake.config.ConfigManager;
import com.stayawake.i18n.LangManager;
import com.stayawake.platform.AutoStartManager;
import com.stayawake.platform.OSDetector;
import com.stayawake.platform.SingleInstanceLock;
import com.stayawake.platform.SleepPreventerManager;
import com.stayawake.service.BatteryMonitorService;
import com.stayawake.service.GlobalHotkeyService;
import com.stayawake.service.ProcessMonitorService;
import com.stayawake.state.ReactiveStateStore;
import com.stayawake.state.SwingEdtScheduler;
import com.stayawake.ui.SettingsFrame;
import com.stayawake.ui.ThemeManager;
import com.stayawake.ui.TrayManager;

import io.reactivex.rxjava3.plugins.RxJavaPlugins;
import io.reactivex.rxjava3.schedulers.Schedulers;

public final class Main {
	private static final Logger logger = LoggerFactory.getLogger(Main.class);

	private final Object lifecycleLock = new Object();
	private final AtomicBoolean shutdownExecuted = new AtomicBoolean(false);

	private volatile SingleInstanceLock instanceLock;
	private volatile ReactiveStateStore stateStore;
	private volatile SleepPreventerManager sleepPreventerManager;
	private volatile BatteryMonitorService batteryMonitorService;
	private volatile ProcessMonitorService processMonitorService;
	private volatile GlobalHotkeyService hotkeyService;
	private volatile SettingsFrame settingsFrame;
	private volatile TrayManager trayManager;

	public static void main(String[] args) {
		// Prevent macOS Dock icon clutter when running as a menu bar tray utility
		if (OSDetector.current() == OSDetector.MACOS) {
			System.setProperty("apple.awt.UIElement", "true");
		}

		RxJavaPlugins.setErrorHandler(err -> logger.error("Unhandled RxJava error captured", err));

		Main app = new Main();
		app.start();
	}

	private void start() {
		SingleInstanceLock lock = new SingleInstanceLock(ConfigManager.defaultConfigDir());
		if (!lock.tryAcquire()) {
			logger.warn("Another StayAwake instance is already running (lock={}). Exiting.", lock.getLockFile());
			return;
		}
		this.instanceLock = lock;

		logger.info("Application starting: os={}, javaVersion={}", OSDetector.current(),
				System.getProperty("java.version"));

		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			logger.info("ShutdownHook triggered");
			shutdown(false);
		}, "stayawake-shutdown-hook"));

		synchronized (lifecycleLock) {
			if (shutdownExecuted.get()) {
				return;
			}

			ConfigManager configManager = new ConfigManager();
			AppConfig initialConfig = configManager.load();
			LangManager langManager = new LangManager(initialConfig.getLocale());

			this.stateStore = new ReactiveStateStore(initialConfig, configManager, langManager);
			this.sleepPreventerManager = new SleepPreventerManager();
			this.batteryMonitorService = new BatteryMonitorService(stateStore);
			this.processMonitorService = new ProcessMonitorService(stateStore);
			this.hotkeyService = new GlobalHotkeyService();
			AutoStartManager autoStartManager = new AutoStartManager();

			// Bind reactive active state stream -> native OS sleep preventer on IO thread
			stateStore.trackDisposable(stateStore.activeStream().observeOn(Schedulers.io()).subscribe(
					active -> sleepPreventerManager.applyActiveState(active),
					err -> logger.error("Active state pipeline failure", err)));

			// Bind reactive hotkey config stream -> GlobalHotkeyService
			stateStore.trackDisposable(stateStore.hotkeyStream().subscribe(hotkey -> hotkeyService.updateHotkey(hotkey),
					err -> logger.error("Hotkey config stream failure", err)));

			// Launch Swing UI and bind EDT streams
			SwingUtilities.invokeLater(() -> initUiAndServices(initialConfig, langManager, autoStartManager));
		}
	}

	private void initUiAndServices(AppConfig initialConfig, LangManager langManager,
			AutoStartManager autoStartManager) {
		synchronized (lifecycleLock) {
			if (shutdownExecuted.get()) {
				return;
			}

			ThemeManager.applyTheme(initialConfig.getTheme());

			SettingsFrame frame = new SettingsFrame(stateStore, langManager, autoStartManager, hotkeyService);
			TrayManager tray = new TrayManager(stateStore, langManager, processMonitorService, frame,
					() -> shutdown(true));

			this.settingsFrame = frame;
			this.trayManager = tray;

			if (!tray.init()) {
				shutdown(true);
				return;
			}

			// Runtime theme updates on EDT
			stateStore.trackDisposable(stateStore.themeStream().skip(1).observeOn(SwingEdtScheduler.instance())
					.subscribe(ThemeManager::applyTheme));

			// Global hotkey trigger -> Toggle action on EDT
			stateStore.trackDisposable(hotkeyService.hotkeyTriggers().observeOn(SwingEdtScheduler.instance())
					.subscribe(spec -> tray.handleToggleAction()));

			// Start background services only if not shutting down
			batteryMonitorService.start();
			processMonitorService.start();
			hotkeyService.start(initialConfig.getHotkey());

			logger.info("Application ready: locale={}, theme={}, hotkey={}", initialConfig.getLocale(),
					initialConfig.getTheme(), initialConfig.getHotkey());
		}
	}

	private void shutdown(boolean exitJvm) {
		if (!shutdownExecuted.compareAndSet(false, true)) {
			return;
		}
		logger.info("Application shutting down: exitJvm={}", exitJvm);

		synchronized (lifecycleLock) {
			if (batteryMonitorService != null) {
				batteryMonitorService.stop();
			}
			if (processMonitorService != null) {
				processMonitorService.stop();
			}
			if (hotkeyService != null) {
				hotkeyService.stop();
			}
			if (stateStore != null) {
				stateStore.dispose();
			}
			if (sleepPreventerManager != null) {
				sleepPreventerManager.shutdown();
			}
		}

		TrayManager tray = this.trayManager;
		SettingsFrame frame = this.settingsFrame;

		// Remove TrayIcon immediately (SystemTray.remove is thread-safe)
		if (tray != null) {
			tray.disposeTrayIconOnly();
		}

		Runnable uiCleanup = () -> {
			if (tray != null) {
				tray.dispose();
			}
			if (frame != null) {
				frame.disposeResources();
			}
		};

		if (SwingUtilities.isEventDispatchThread()) {
			uiCleanup.run();
		} else {
			try {
				SwingUtilities.invokeLater(uiCleanup);
			} catch (Throwable ignored) {
				// EDT may already be unavailable during JVM shutdown hook
			}
		}

		SingleInstanceLock lock = this.instanceLock;
		if (lock != null) {
			lock.release();
		}

		logger.info("Application shutdown complete");
		if (exitJvm) {
			System.exit(0);
		}
	}
}