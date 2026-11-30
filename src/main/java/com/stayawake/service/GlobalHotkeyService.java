package com.stayawake.service;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.github.kwhat.jnativehook.GlobalScreen;
import com.github.kwhat.jnativehook.NativeHookException;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.subjects.PublishSubject;
import io.reactivex.rxjava3.subjects.Subject;

/**
 * Bridges JNativeHook global keyboard events into an RxJava Observable while
 * suppressing JUL log noise and serializing native hook lifecycle.
 */
public final class GlobalHotkeyService implements NativeKeyListener {
	private static final Logger logger = LoggerFactory.getLogger(GlobalHotkeyService.class);

	private final Object hookLock = new Object();
	private final AtomicReference<HotkeySpec> activeSpec = new AtomicReference<>(HotkeySpec.parse("CTRL+ALT+S"));
	private final Subject<HotkeySpec> triggerSubject = PublishSubject.<HotkeySpec>create().toSerialized();

	private boolean registered = false;
	private boolean closed = false;
	private volatile boolean suspendedForCapture = false;

	public void start(String initialHotkey) {
		synchronized (hookLock) {
			if (closed || registered) {
				return;
			}
			updateHotkey(initialHotkey);
			suppressNativeHookLogs();
			try {
				GlobalScreen.registerNativeHook();
				GlobalScreen.addNativeKeyListener(this);
				registered = true;
				logger.info("GlobalHotkeyService registered: hotkey={}", activeSpec.get().format());
			} catch (NativeHookException e) {
				logger.error("Global hotkey hook registration failed: hotkey={}", activeSpec.get().format(), e);
			}
		}
	}

	public void updateHotkey(String hotkeyString) {
		HotkeySpec parsed = HotkeySpec.parse(hotkeyString);
		activeSpec.set(parsed);
		logger.info("Global hotkey updated: hotkey={}", parsed.format());
	}

	public void setSuspendedForCapture(boolean suspended) {
		this.suspendedForCapture = suspended;
		logger.debug("Global hotkey listener capture suspension changed: suspended={}", suspended);
	}

	public Observable<HotkeySpec> hotkeyTriggers() {
		return triggerSubject.hide().throttleFirst(400, TimeUnit.MILLISECONDS);
	}

	@Override
	public void nativeKeyPressed(NativeKeyEvent e) {
		if (suspendedForCapture) {
			return;
		}
		HotkeySpec spec = activeSpec.get();
		if (spec != null && spec.matches(e)) {
			logger.debug("Global hotkey pressed: hotkey={}", spec.format());
			triggerSubject.onNext(spec);
		}
	}

	public void stop() {
		synchronized (hookLock) {
			closed = true;
			if (registered) {
				registered = false;
				try {
					GlobalScreen.removeNativeKeyListener(this);
					GlobalScreen.unregisterNativeHook();
					logger.info("GlobalHotkeyService unregistered");
				} catch (NativeHookException e) {
					logger.warn("Global hotkey unregister failed", e);
				}
			}
		}
	}

	private void suppressNativeHookLogs() {
		java.util.logging.Logger julLogger = java.util.logging.Logger
				.getLogger(GlobalScreen.class.getPackage().getName());
		julLogger.setLevel(Level.OFF);
		julLogger.setUseParentHandlers(false);
	}
}