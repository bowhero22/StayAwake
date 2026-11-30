package com.stayawake.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Map;
import java.util.Optional;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;

import com.stayawake.config.AppConfig;
import com.stayawake.config.AppTheme;
import com.stayawake.i18n.LangManager;
import com.stayawake.platform.AutoStartManager;
import com.stayawake.service.GlobalHotkeyService;
import com.stayawake.service.HotkeySpec;
import com.stayawake.state.AppState;
import com.stayawake.state.BatteryState;
import com.stayawake.state.ReactiveStateStore;
import com.stayawake.state.SwingEdtScheduler;

import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * Lightweight settings & status window with live reactive state binding and
 * zero-restart i18n.
 */
public final class SettingsFrame extends JFrame {
	private final ReactiveStateStore stateStore;
	private final LangManager lang;
	private final AutoStartManager autoStartManager;
	private final GlobalHotkeyService hotkeyService;
	private final CompositeDisposable disposables = new CompositeDisposable();

	private final JTabbedPane tabbedPane = new JTabbedPane();

	// Status Tab
	private final JLabel statusModeTitleLabel = new JLabel();
	private final JLabel statusModeValueLabel = new JLabel();
	private final JLabel statusBatteryTitleLabel = new JLabel();
	private final JLabel statusBatteryValueLabel = new JLabel();
	private final JLabel statusHotkeyTitleLabel = new JLabel();
	private final JLabel statusHotkeyValueLabel = new JLabel();
	private final JButton deactivateBtn = new JButton();

	// General Tab
	private final JLabel themeLabel = new JLabel();
	private final JComboBox<AppTheme> themeCombo = new JComboBox<>(AppTheme.values());
	private final JLabel languageLabel = new JLabel();
	private final JComboBox<LocaleItem> languageCombo = new JComboBox<>();
	private final JLabel hotkeyLabel = new JLabel();
	private final JTextField hotkeyField = new JTextField(14);
	private final JButton captureHotkeyBtn = new JButton();
	private final JLabel defaultTimerLabel = new JLabel();
	private final JSpinner defaultTimerSpinner = new JSpinner(new SpinnerNumberModel(60, 1, 1440, 5));
	private final JCheckBox autoStartCheckbox = new JCheckBox();

	// Battery Tab
	private final JCheckBox batteryEnableCheckbox = new JCheckBox();
	private final JLabel batteryThresholdLabel = new JLabel();
	private final JSlider batteryThresholdSlider = new JSlider(5, 50, 20);
	private final JCheckBox blockReactivationCheckbox = new JCheckBox();
	private final JLabel noBatteryNoticeLabel = new JLabel();

	// Footer
	private final JLabel feedbackLabel = new JLabel();
	private final JButton saveBtn = new JButton();
	private final JButton closeBtn = new JButton();

	private boolean capturingHotkey = false;

	public SettingsFrame(ReactiveStateStore stateStore, LangManager lang, AutoStartManager autoStartManager,
			GlobalHotkeyService hotkeyService) {
		this.stateStore = stateStore;
		this.lang = lang;
		this.autoStartManager = autoStartManager;
		this.hotkeyService = hotkeyService;

		setDefaultCloseOperation(HIDE_ON_CLOSE);
		setMinimumSize(new Dimension(520, 380));
		initLocaleCombo();
		buildLayout();
		bindEvents();
		loadFromConfig(stateStore.currentState().config());
		applyTranslations();
		renderLiveStatus(stateStore.currentState());
		subscribeStreams();
		pack();
		setLocationRelativeTo(null);
	}

	private void initLocaleCombo() {
		for (Map.Entry<String, String> entry : LangManager.getSupportedLocales().entrySet()) {
			languageCombo.addItem(new LocaleItem(entry.getKey(), entry.getValue()));
		}
	}

	private void buildLayout() {
		// 1. General Tab
		JPanel generalPanel = new JPanel(new GridBagLayout());
		generalPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
		GridBagConstraints gc = baseConstraints();

		gc.gridx = 0;
		gc.gridy = 0;
		gc.weightx = 0;
		generalPanel.add(themeLabel, gc);
		gc.gridx = 1;
		gc.gridwidth = 2;
		gc.weightx = 1;
		generalPanel.add(themeCombo, gc);

		gc.gridx = 0;
		gc.gridy = 1;
		gc.gridwidth = 1;
		gc.weightx = 0;
		generalPanel.add(languageLabel, gc);
		gc.gridx = 1;
		gc.gridwidth = 2;
		gc.weightx = 1;
		generalPanel.add(languageCombo, gc);

		gc.gridx = 0;
		gc.gridy = 2;
		gc.gridwidth = 1;
		gc.weightx = 0;
		generalPanel.add(hotkeyLabel, gc);
		hotkeyField.setEditable(false);
		gc.gridx = 1;
		gc.weightx = 1;
		generalPanel.add(hotkeyField, gc);
		gc.gridx = 2;
		gc.weightx = 0;
		generalPanel.add(captureHotkeyBtn, gc);

		gc.gridx = 0;
		gc.gridy = 3;
		gc.weightx = 0;
		generalPanel.add(defaultTimerLabel, gc);
		gc.gridx = 1;
		gc.gridwidth = 2;
		gc.weightx = 1;
		generalPanel.add(defaultTimerSpinner, gc);

		gc.gridx = 0;
		gc.gridy = 4;
		gc.gridwidth = 3;
		gc.weightx = 1;
		generalPanel.add(autoStartCheckbox, gc);

		// 2. Battery Tab
		JPanel batteryPanel = new JPanel(new GridBagLayout());
		batteryPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
		GridBagConstraints bc = baseConstraints();

		bc.gridx = 0;
		bc.gridy = 0;
		bc.weightx = 1;
		batteryPanel.add(batteryEnableCheckbox, bc);

		bc.gridy = 1;
		batteryPanel.add(batteryThresholdLabel, bc);

		batteryThresholdSlider.setMajorTickSpacing(10);
		batteryThresholdSlider.setMinorTickSpacing(5);
		batteryThresholdSlider.setPaintTicks(true);
		batteryThresholdSlider.setPaintLabels(true);
		bc.gridy = 2;
		batteryPanel.add(batteryThresholdSlider, bc);

		bc.gridy = 3;
		batteryPanel.add(blockReactivationCheckbox, bc);

		bc.gridy = 4;
		batteryPanel.add(noBatteryNoticeLabel, bc);

		// 3. Status Tab
		JPanel statusPanel = new JPanel(new GridBagLayout());
		statusPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
		GridBagConstraints sc = baseConstraints();

		sc.gridx = 0;
		sc.gridy = 0;
		sc.weightx = 0;
		statusPanel.add(statusModeTitleLabel, sc);
		sc.gridx = 1;
		sc.weightx = 1;
		statusPanel.add(statusModeValueLabel, sc);

		sc.gridx = 0;
		sc.gridy = 1;
		sc.weightx = 0;
		statusPanel.add(statusBatteryTitleLabel, sc);
		sc.gridx = 1;
		sc.weightx = 1;
		statusPanel.add(statusBatteryValueLabel, sc);

		sc.gridx = 0;
		sc.gridy = 2;
		sc.weightx = 0;
		statusPanel.add(statusHotkeyTitleLabel, sc);
		sc.gridx = 1;
		sc.weightx = 1;
		statusPanel.add(statusHotkeyValueLabel, sc);

		sc.gridx = 0;
		sc.gridy = 3;
		sc.gridwidth = 2;
		sc.fill = GridBagConstraints.NONE;
		sc.anchor = GridBagConstraints.WEST;
		statusPanel.add(deactivateBtn, sc);

		tabbedPane.addTab("", generalPanel);
		tabbedPane.addTab("", batteryPanel);
		tabbedPane.addTab("", statusPanel);

		// Footer
		JPanel footerRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
		footerRight.add(closeBtn);
		footerRight.add(saveBtn);

		JPanel footer = new JPanel(new BorderLayout());
		footer.setBorder(BorderFactory.createEmptyBorder(4, 12, 6, 8));
		footer.add(feedbackLabel, BorderLayout.WEST);
		footer.add(footerRight, BorderLayout.EAST);

		setLayout(new BorderLayout());
		add(tabbedPane, BorderLayout.CENTER);
		add(footer, BorderLayout.SOUTH);
	}

	private GridBagConstraints baseConstraints() {
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(6, 6, 6, 6);
		c.fill = GridBagConstraints.HORIZONTAL;
		c.anchor = GridBagConstraints.WEST;
		return c;
	}

	private void bindEvents() {
		batteryThresholdSlider.addChangeListener(e -> updateThresholdLabel());
		batteryEnableCheckbox.addActionListener(e -> updateBatteryControlsState());

		deactivateBtn.addActionListener(e -> stateStore.deactivate("settings_deactivate_button"));
		closeBtn.addActionListener(e -> {
			stopHotkeyCapture();
			setVisible(false);
		});
		saveBtn.addActionListener(e -> saveSettings());

		captureHotkeyBtn.addActionListener(e -> toggleHotkeyCapture());
		hotkeyField.addFocusListener(new FocusAdapter() {
			@Override
			public void focusLost(FocusEvent e) {
				stopHotkeyCapture();
			}
		});
		hotkeyField.addKeyListener(new KeyAdapter() {
			@Override
			public void keyPressed(KeyEvent e) {
				if (!capturingHotkey) {
					return;
				}
				e.consume();
				if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
					stopHotkeyCapture();
					return;
				}
				Optional<HotkeySpec> captured = HotkeySpec.fromAwtKeyEvent(e);
				if (captured.isPresent()) {
					hotkeyField.setText(captured.get().format());
					stopHotkeyCapture();
				}
			}
		});

		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				stopHotkeyCapture();
			}
		});
	}

	private void toggleHotkeyCapture() {
		if (capturingHotkey) {
			stopHotkeyCapture();
		} else {
			capturingHotkey = true;
			hotkeyService.setSuspendedForCapture(true);
			captureHotkeyBtn.setText(lang.get("settings.general.hotkey.listening"));
			hotkeyField.requestFocusInWindow();
		}
	}

	private void stopHotkeyCapture() {
		if (capturingHotkey) {
			capturingHotkey = false;
			hotkeyService.setSuspendedForCapture(false);
			captureHotkeyBtn.setText(lang.get("settings.general.hotkey.capture"));
		}
	}

	private void saveSettings() {
		stopHotkeyCapture();
		AppConfig currentCfg = stateStore.currentState().config();
		AppConfig next = currentCfg.copy();

		next.setTheme((AppTheme) themeCombo.getSelectedItem());
		LocaleItem selectedLocale = (LocaleItem) languageCombo.getSelectedItem();
		if (selectedLocale != null) {
			next.setLocale(selectedLocale.code());
		}
		next.setHotkey(hotkeyField.getText().trim());
		next.setDefaultTimerMinutes((Integer) defaultTimerSpinner.getValue());
		next.setBatterySafeguardEnabled(batteryEnableCheckbox.isSelected());
		next.setBatteryThresholdPercent(batteryThresholdSlider.getValue());
		next.setBlockReactivationBelowThreshold(blockReactivationCheckbox.isSelected());

		boolean requestedAutoStart = autoStartCheckbox.isSelected();
		if (requestedAutoStart != currentCfg.isAutoStart()) {
			boolean ok = autoStartManager.setAutoStart(requestedAutoStart);
			if (!ok) {
				autoStartCheckbox.setSelected(currentCfg.isAutoStart());
				JOptionPane.showMessageDialog(this, lang.get("settings.general.autostart.failed"),
						lang.get("settings.title"), JOptionPane.WARNING_MESSAGE);
				next.setAutoStart(currentCfg.isAutoStart());
			} else {
				next.setAutoStart(requestedAutoStart);
			}
		}

		stateStore.updateConfig(next);
		loadFromConfig(stateStore.currentState().config());
		feedbackLabel.setText(lang.get("settings.saved.message"));
	}

	private void loadFromConfig(AppConfig cfg) {
		themeCombo.setSelectedItem(cfg.getTheme());
		for (int i = 0; i < languageCombo.getItemCount(); i++) {
			if (languageCombo.getItemAt(i).code().equals(cfg.getLocale())) {
				languageCombo.setSelectedIndex(i);
				break;
			}
		}
		hotkeyField.setText(cfg.getHotkey());
		defaultTimerSpinner.setValue(cfg.getDefaultTimerMinutes());
		autoStartCheckbox.setSelected(cfg.isAutoStart());
		batteryEnableCheckbox.setSelected(cfg.isBatterySafeguardEnabled());
		batteryThresholdSlider.setValue(cfg.getBatteryThresholdPercent());
		blockReactivationCheckbox.setSelected(cfg.isBlockReactivationBelowThreshold());
		updateBatteryControlsState();
	}

	private void subscribeStreams() {
		disposables.add(
				stateStore.stateStream().observeOn(SwingEdtScheduler.instance()).subscribe(this::renderLiveStatus));

		disposables.add(stateStore.localeStream().observeOn(SwingEdtScheduler.instance()).subscribe(locale -> {
			applyTranslations();
			renderLiveStatus(stateStore.currentState());
		}));
	}

	public void openAndFocus() {
		stopHotkeyCapture();
		loadFromConfig(stateStore.currentState().config());
		feedbackLabel.setText("");
		applyTranslations();
		renderLiveStatus(stateStore.currentState());
		setVisible(true);
		toFront();
		requestFocus();
	}

	private void applyTranslations() {
		setTitle(lang.get("settings.title"));
		tabbedPane.setTitleAt(0, lang.get("settings.tab.general"));
		tabbedPane.setTitleAt(1, lang.get("settings.tab.battery"));
		tabbedPane.setTitleAt(2, lang.get("settings.tab.status"));

		themeLabel.setText(lang.get("settings.general.theme"));
		languageLabel.setText(lang.get("settings.general.language"));
		hotkeyLabel.setText(lang.get("settings.general.hotkey"));
		captureHotkeyBtn.setText(capturingHotkey ? lang.get("settings.general.hotkey.listening")
				: lang.get("settings.general.hotkey.capture"));
		defaultTimerLabel.setText(lang.get("settings.general.default_timer"));
		autoStartCheckbox.setText(lang.get("settings.general.autostart"));

		batteryEnableCheckbox.setText(lang.get("settings.battery.enable"));
		updateThresholdLabel();
		blockReactivationCheckbox.setText(lang.get("settings.battery.block_reactivation"));
		noBatteryNoticeLabel.setText(lang.get("settings.battery.not_available"));

		statusModeTitleLabel.setText(lang.get("settings.status.state"));
		statusBatteryTitleLabel.setText(lang.get("settings.status.battery"));
		statusHotkeyTitleLabel.setText(lang.get("settings.status.hotkey"));
		deactivateBtn.setText(lang.get("settings.btn.deactivate"));

		saveBtn.setText(lang.get("settings.btn.save"));
		closeBtn.setText(lang.get("settings.btn.close"));
		pack();
	}

	private void updateThresholdLabel() {
		batteryThresholdLabel.setText(lang.get("settings.battery.threshold", batteryThresholdSlider.getValue()));
	}

	private void updateBatteryControlsState() {
		boolean hasBattery = stateStore.currentState().batteryState().batteryPresent();
		boolean enabled = batteryEnableCheckbox.isSelected() && hasBattery;
		batteryEnableCheckbox.setEnabled(hasBattery);
		batteryThresholdSlider.setEnabled(enabled);
		blockReactivationCheckbox.setEnabled(enabled);
		noBatteryNoticeLabel.setVisible(!hasBattery);
	}

	private void renderLiveStatus(AppState state) {
		statusModeValueLabel.setText(formatModeLabel(state, lang));
		BatteryState bs = state.batteryState();
		if (!bs.batteryPresent()) {
			statusBatteryValueLabel.setText(lang.get("settings.status.battery.none"));
		} else if (bs.acConnected()) {
			statusBatteryValueLabel.setText(lang.get("settings.status.battery.ac", bs.levelPercent()));
		} else {
			statusBatteryValueLabel.setText(lang.get("settings.status.battery.discharging", bs.levelPercent()));
		}
		statusHotkeyValueLabel.setText(state.config().getHotkey());
		deactivateBtn.setEnabled(state.isActive());
		updateBatteryControlsState();
	}

	public static String formatModeLabel(AppState state, LangManager lang) {
		return switch (state.mode()) {
		case INACTIVE -> lang.get("status.inactive");
		case TOGGLE -> lang.get("status.active.toggle");
		case TIMER -> lang.get("status.active.timer", formatDuration(state.remainingSeconds()));
		case PROCESS_WATCH ->
			lang.get("status.active.process", state.watchedProcessName() != null ? state.watchedProcessName() : "?",
					state.watchedPid() != null ? String.valueOf(state.watchedPid()) : "?");
		};
	}

	public static String formatDuration(long totalSeconds) {
		long clamped = Math.max(0L, totalSeconds);
		long hours = clamped / 3600;
		long minutes = (clamped % 3600) / 60;
		long seconds = clamped % 60;
		return String.format("%02d:%02d:%02d", hours, minutes, seconds);
	}

	public void disposeResources() {
		stopHotkeyCapture();
		disposables.dispose();
		dispose();
	}

	private record LocaleItem(String code, String displayName) {
		@Override
		public String toString() {
			return displayName;
		}
	}
}