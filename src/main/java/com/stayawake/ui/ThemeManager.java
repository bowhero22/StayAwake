package com.stayawake.ui;

import java.awt.Component;

import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.stayawake.config.AppTheme;

public final class ThemeManager {
	private static final Logger logger = LoggerFactory.getLogger(ThemeManager.class);

	private ThemeManager() {
	}

	public static void applyTheme(AppTheme theme) {
		AppTheme target = theme != null ? theme : AppTheme.DARK;
		LookAndFeel laf = switch (target) {
		case LIGHT -> new FlatLightLaf();
		case DARK -> new FlatDarkLaf();
		case INTELLIJ -> new FlatIntelliJLaf();
		case DARCULA -> new FlatDarculaLaf();
		};
		boolean ok = FlatLaf.setup(laf);
		FlatLaf.updateUI();
		logger.info("Theme applied: theme={}, success={}", target, ok);
	}

	public static void updateComponentTree(Component component) {
		if (component != null) {
			SwingUtilities.updateComponentTreeUI(component);
		}
	}
}