package com.stayawake.ui;

import java.awt.AWTException;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.SystemTray;
import java.awt.Toolkit;
import java.awt.TrayIcon;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Optional;
import java.util.function.Function;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.stayawake.i18n.LangManager;
import com.stayawake.platform.OSDetector;
import com.stayawake.service.ProcessInfo;
import com.stayawake.service.ProcessMonitorService;
import com.stayawake.state.AppNotification;
import com.stayawake.state.AppState;
import com.stayawake.state.BatteryState;
import com.stayawake.state.ReactiveStateStore;
import com.stayawake.state.SwingEdtScheduler;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Manages the SystemTray icon, FlatLaf-styled Swing JPopupMenu, HiDPI icon
 * rendering, multi-monitor positioning, and live i18n.
 */
public final class TrayManager {
	private static final Logger logger = LoggerFactory.getLogger(TrayManager.class);

	private final ReactiveStateStore stateStore;
	private final LangManager lang;
	private final ProcessMonitorService processMonitorService;
	private final SettingsFrame settingsFrame;
	private final Runnable onExitRequest;
	private final CompositeDisposable disposables = new CompositeDisposable();

	private volatile TrayIcon trayIcon;
	private Image activeIcon;
	private Image inactiveIcon;
	private Boolean lastRenderedActive;

	private JDialog popupOwnerDialog;
	private JPopupMenu popupMenu;
	private JMenuItem statusItem;
	private JMenuItem toggleItem;
	private JMenu timerMenu;
	private JMenuItem timer30mItem;
	private JMenuItem timer1hItem;
	private JMenuItem timer2hItem;
	private JMenuItem timerCustomItem;
	private JMenuItem processWatchItem;
	private JMenuItem settingsItem;
	private JMenuItem exitItem;

	public TrayManager(ReactiveStateStore stateStore, LangManager lang, ProcessMonitorService processMonitorService,
			SettingsFrame settingsFrame, Runnable onExitRequest) {
		this.stateStore = stateStore;
		this.lang = lang;
		this.processMonitorService = processMonitorService;
		this.settingsFrame = settingsFrame;
		this.onExitRequest = onExitRequest;
	}

	public boolean init() {
		if (!SystemTray.isSupported()) {
			logger.error("SystemTray unsupported on current desktop environment");
			JOptionPane.showMessageDialog(null, lang.get("error.tray.unsupported.body"),
					lang.get("error.tray.unsupported.title"), JOptionPane.ERROR_MESSAGE);
			return false;
		}

		SystemTray systemTray = SystemTray.getSystemTray();

		this.activeIcon = TrayIconRenderer.renderMultiResolution(true);
		this.inactiveIcon = TrayIconRenderer.renderMultiResolution(false);

		buildPopupMenu();

		TrayIcon icon = new TrayIcon(inactiveIcon, lang.get("tray.tooltip.inactive"));
		icon.setImageAutoSize(true);
		icon.addMouseListener(new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				if (e.isPopupTrigger()
						|| (OSDetector.current() == OSDetector.MACOS && e.getButton() == MouseEvent.BUTTON1)) {
					showPopupMenu(e.getXOnScreen(), e.getYOnScreen());
				}
			}

			@Override
			public void mouseReleased(MouseEvent e) {
				if (e.isPopupTrigger()) {
					showPopupMenu(e.getXOnScreen(), e.getYOnScreen());
				} else if (OSDetector.current() != OSDetector.MACOS && e.getButton() == MouseEvent.BUTTON1
						&& e.getClickCount() == 2) {
					settingsFrame.openAndFocus();
				}
			}
		});

		try {
			systemTray.add(icon);
			this.trayIcon = icon;
			logger.info("SystemTray icon initialized");
		} catch (AWTException e) {
			logger.error("Failed to attach TrayIcon to SystemTray", e);
			return false;
		}

		subscribeStreams();
		updateFromState(stateStore.currentState());
		return true;
	}

	private void buildPopupMenu() {
		popupOwnerDialog = new JDialog();
		popupOwnerDialog.setUndecorated(true);
		popupOwnerDialog.setAlwaysOnTop(true);
		popupOwnerDialog.setSize(0, 0);
		popupOwnerDialog.addWindowFocusListener(new WindowAdapter() {
			@Override
			public void windowLostFocus(WindowEvent e) {
				hidePopupMenu();
			}
		});

		popupMenu = new JPopupMenu();
		popupMenu.addPopupMenuListener(new PopupMenuListener() {
			@Override
			public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
			}

			@Override
			public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
				if (popupOwnerDialog != null) {
					popupOwnerDialog.setVisible(false);
				}
			}

			@Override
			public void popupMenuCanceled(PopupMenuEvent e) {
				if (popupOwnerDialog != null) {
					popupOwnerDialog.setVisible(false);
				}
			}
		});

		statusItem = new JMenuItem();
		statusItem.setEnabled(false);

		toggleItem = new JMenuItem();
		toggleItem.addActionListener(e -> handleToggleAction());

		timerMenu = new JMenu();
		timer30mItem = new JMenuItem();
		timer30mItem.addActionListener(e -> handleTimerAction(30));
		timer1hItem = new JMenuItem();
		timer1hItem.addActionListener(e -> handleTimerAction(60));
		timer2hItem = new JMenuItem();
		timer2hItem.addActionListener(e -> handleTimerAction(120));
		timerCustomItem = new JMenuItem();
		timerCustomItem.addActionListener(e -> handleCustomTimerAction());

		timerMenu.add(timer30mItem);
		timerMenu.add(timer1hItem);
		timerMenu.add(timer2hItem);
		timerMenu.addSeparator();
		timerMenu.add(timerCustomItem);

		processWatchItem = new JMenuItem();
		processWatchItem.addActionListener(e -> handleProcessWatchAction());

		settingsItem = new JMenuItem();
		settingsItem.addActionListener(e -> settingsFrame.openAndFocus());

		exitItem = new JMenuItem();
		exitItem.addActionListener(e -> onExitRequest.run());

		popupMenu.add(statusItem);
		popupMenu.addSeparator();
		popupMenu.add(toggleItem);
		popupMenu.add(timerMenu);
		popupMenu.add(processWatchItem);
		popupMenu.addSeparator();
		popupMenu.add(settingsItem);
		popupMenu.add(exitItem);

		applyMenuTranslations(stateStore.currentState());
	}

	private void hidePopupMenu() {
		if (popupMenu != null && popupMenu.isVisible()) {
			popupMenu.setVisible(false);
		}
		if (popupOwnerDialog != null && popupOwnerDialog.isVisible()) {
			popupOwnerDialog.setVisible(false);
		}
	}

	private void showPopupMenu(int screenX, int screenY) {
		GraphicsConfiguration gc = findGraphicsConfigurationAt(screenX, screenY);
		Rectangle bounds = gc.getBounds();
		Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(gc);

		int usableMinX = bounds.x + insets.left;
		int usableMaxX = bounds.x + bounds.width - insets.right;
		int usableMinY = bounds.y + insets.top;
		int usableMaxY = bounds.y + bounds.height - insets.bottom;

		Dimension menuSize = popupMenu.getPreferredSize();

		int showX = Math.max(usableMinX, Math.min(screenX, usableMaxX - menuSize.width));
		// Open downward on top menu bars (macOS/GNOME), upward on bottom taskbars
		// (Windows)
		int showY = (screenY - usableMinY < usableMaxY - screenY) ? Math.min(screenY, usableMaxY - menuSize.height)
				: Math.max(usableMinY, screenY - menuSize.height);

		popupOwnerDialog.setLocation(showX, showY);
		popupOwnerDialog.setVisible(true);
		popupOwnerDialog.toFront();
		popupOwnerDialog.requestFocus();

		popupMenu.show(popupOwnerDialog, 0, 0);
	}

	private GraphicsConfiguration findGraphicsConfigurationAt(int x, int y) {
		GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
		for (GraphicsDevice gd : ge.getScreenDevices()) {
			GraphicsConfiguration gc = gd.getDefaultConfiguration();
			if (gc.getBounds().contains(x, y)) {
				return gc;
			}
		}
		return ge.getDefaultScreenDevice().getDefaultConfiguration();
	}

	public void handleToggleAction() {
		AppState current = stateStore.currentState();
		if (current.isActive()) {
			stateStore.deactivate("manual_toggle_off");
			return;
		}
		if (confirmBatteryOverrideIfNeeded()) {
			stateStore.toggleManual(true);
		}
	}

	private void handleTimerAction(int minutes) {
		if (confirmBatteryOverrideIfNeeded()) {
			stateStore.startTimerMinutes(minutes, true);
		}
	}

	private void handleCustomTimerAction() {
		int defaultMin = stateStore.currentState().config().getDefaultTimerMinutes();
		String input = withDialogOwner(owner -> (String) JOptionPane.showInputDialog(owner,
				lang.get("dialog.timer.prompt"), lang.get("dialog.timer.title"), JOptionPane.QUESTION_MESSAGE, null,
				null, String.valueOf(defaultMin)));
		if (input == null) {
			return;
		}
		try {
			int minutes = Integer.parseInt(input.trim());
			if (minutes < 1 || minutes > 1440) {
				throw new NumberFormatException("Out of range");
			}
			handleTimerAction(minutes);
		} catch (NumberFormatException ex) {
			withDialogOwner(owner -> {
				JOptionPane.showMessageDialog(owner, lang.get("dialog.timer.invalid"), lang.get("dialog.timer.title"),
						JOptionPane.WARNING_MESSAGE);
				return null;
			});
		}
	}

	private void handleProcessWatchAction() {
		Optional<ProcessInfo> picked = withDialogOwner(
				owner -> ProcessPickerDialog.showPicker(owner, processMonitorService, lang));
		picked.ifPresent(info -> {
			if (confirmBatteryOverrideIfNeeded()) {
				stateStore.startProcessWatch(info.pid(), info.name(), info.startTime(), true);
			}
		});
	}

	private <T> T withDialogOwner(Function<Frame, T> dialogTask) {
		if (settingsFrame.isVisible()) {
			return dialogTask.apply(settingsFrame);
		}
		JFrame tempOwner = new JFrame();
		tempOwner.setUndecorated(true);
		tempOwner.setType(Window.Type.UTILITY);
		tempOwner.setAlwaysOnTop(true);
		tempOwner.setSize(0, 0);
		tempOwner.setLocationRelativeTo(null);
		tempOwner.setVisible(true);
		tempOwner.toFront();
		try {
			return dialogTask.apply(tempOwner);
		} finally {
			tempOwner.dispose();
		}
	}

	/**
	 * Checks battery safeguard rules before manual activation. Returns true if
	 * activation may proceed (with bypass flag), false if blocked or cancelled.
	 */
	private boolean confirmBatteryOverrideIfNeeded() {
		AppState state = stateStore.currentState();
		if (stateStore.isBlockedByBattery(state)) {
			stateStore.notifyBatteryBlocked();
			return false;
		}
		if (stateStore.requiresLowBatteryConfirmation()) {
			BatteryState bs = state.batteryState();
			int threshold = state.config().getBatteryThresholdPercent();
			int choice = withDialogOwner(owner -> JOptionPane.showConfirmDialog(owner,
					lang.get("dialog.battery.warn.message", bs.levelPercent(), threshold),
					lang.get("dialog.battery.warn.title"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE));
			return choice == JOptionPane.YES_OPTION;
		}
		return true;
	}

	private void subscribeStreams() {
		disposables
				.add(stateStore.stateStream().observeOn(SwingEdtScheduler.instance()).subscribe(this::updateFromState));

		disposables.add(stateStore.localeStream().observeOn(SwingEdtScheduler.instance())
				.subscribe(locale -> applyMenuTranslations(stateStore.currentState())));

		disposables.add(stateStore.themeStream().skip(1).observeOn(SwingEdtScheduler.instance())
				.subscribe(theme -> ThemeManager.updateComponentTree(popupMenu)));

		disposables.add(stateStore.notificationStream().observeOn(SwingEdtScheduler.instance())
				.subscribe(this::displayNotification));
	}

	private void updateFromState(AppState state) {
		TrayIcon icon = this.trayIcon;
		if (icon == null) {
			return;
		}
		boolean active = state.isActive();
		if (lastRenderedActive == null || lastRenderedActive != active) {
			icon.setImage(active ? activeIcon : inactiveIcon);
			lastRenderedActive = active;
		}
		icon.setToolTip(buildTooltip(state));
		statusItem.setText(lang.get("tray.menu.status", SettingsFrame.formatModeLabel(state, lang)));
		toggleItem.setText(active ? lang.get("tray.menu.toggle.disable") : lang.get("tray.menu.toggle.enable"));
	}

	private void applyMenuTranslations(AppState state) {
		statusItem.setText(lang.get("tray.menu.status", SettingsFrame.formatModeLabel(state, lang)));
		toggleItem
				.setText(state.isActive() ? lang.get("tray.menu.toggle.disable") : lang.get("tray.menu.toggle.enable"));
		timerMenu.setText(lang.get("tray.menu.timer"));
		timer30mItem.setText(lang.get("tray.menu.timer.30m"));
		timer1hItem.setText(lang.get("tray.menu.timer.1h"));
		timer2hItem.setText(lang.get("tray.menu.timer.2h"));
		timerCustomItem.setText(lang.get("tray.menu.timer.custom"));
		processWatchItem.setText(lang.get("tray.menu.process"));
		settingsItem.setText(lang.get("tray.menu.settings"));
		exitItem.setText(lang.get("tray.menu.exit"));
		TrayIcon icon = this.trayIcon;
		if (icon != null) {
			icon.setToolTip(buildTooltip(state));
		}
	}

	private String buildTooltip(AppState state) {
		return switch (state.mode()) {
		case INACTIVE -> lang.get("tray.tooltip.inactive");
		case TOGGLE -> lang.get("tray.tooltip.toggle");
		case TIMER -> lang.get("tray.tooltip.timer", SettingsFrame.formatDuration(state.remainingSeconds()));
		case PROCESS_WATCH ->
			lang.get("tray.tooltip.process", state.watchedProcessName() != null ? state.watchedProcessName() : "?",
					state.watchedPid() != null ? String.valueOf(state.watchedPid()) : "?");
		};
	}

	private void displayNotification(AppNotification notification) {
		String title = lang.get(notification.titleKey());
		String body = lang.get(notification.bodyKey(), notification.bodyArgsArray());

		TrayIcon icon = this.trayIcon;
		if (icon != null) {
			icon.displayMessage(title, body, notification.messageType());
		}
		if (OSDetector.current() == OSDetector.LINUX) {
			Schedulers.io().scheduleDirect(() -> sendLinuxDesktopNotification(title, body, notification.messageType()));
		}
		logger.debug("Tray notification displayed: titleKey={}, type={}", notification.titleKey(),
				notification.messageType());
	}

	private void sendLinuxDesktopNotification(String title, String body, TrayIcon.MessageType type) {
		try {
			String urgency = type == TrayIcon.MessageType.WARNING || type == TrayIcon.MessageType.ERROR ? "critical"
					: "normal";
			new ProcessBuilder("notify-send", "-a", "StayAwake", "-u", urgency, title, body)
					.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)
					.start();
		} catch (Exception ignored) {
			// notify-send is optional on minimal Linux desktops
		}
	}

	public void disposeTrayIconOnly() {
		TrayIcon icon = this.trayIcon;
		this.trayIcon = null;
		if (icon != null && SystemTray.isSupported()) {
			try {
				SystemTray.getSystemTray().remove(icon);
			} catch (Throwable ignored) {
			}
		}
	}

	public void dispose() {
		disposables.dispose();
		disposeTrayIconOnly();
		if (popupOwnerDialog != null) {
			popupOwnerDialog.dispose();
		}
	}
}