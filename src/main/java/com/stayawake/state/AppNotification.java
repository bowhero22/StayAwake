package com.stayawake.state;

import java.awt.TrayIcon;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record AppNotification(String titleKey, String bodyKey, List<Object> bodyArgs,
		TrayIcon.MessageType messageType) {

	public AppNotification {
		bodyArgs = bodyArgs == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(bodyArgs));
	}

	public Object[] bodyArgsArray() {
		return bodyArgs.toArray();
	}

	public static AppNotification info(String titleKey, String bodyKey, Object... args) {
		return new AppNotification(titleKey, bodyKey, toImmutableList(args), TrayIcon.MessageType.INFO);
	}

	public static AppNotification warning(String titleKey, String bodyKey, Object... args) {
		return new AppNotification(titleKey, bodyKey, toImmutableList(args), TrayIcon.MessageType.WARNING);
	}

	private static List<Object> toImmutableList(Object... args) {
		if (args == null || args.length == 0) {
			return List.of();
		}
		List<Object> list = new ArrayList<>(args.length);
		Collections.addAll(list, args);
		return Collections.unmodifiableList(list);
	}
}