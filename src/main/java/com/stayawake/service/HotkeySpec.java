package com.stayawake.service;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.github.kwhat.jnativehook.NativeInputEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;

/**
 * Immutable, locale-independent representation of a global hotkey combination
 * such as "CTRL+ALT+S" across Swing KeyEvents and JNativeHook NativeKeyEvents.
 */
public record HotkeySpec(boolean ctrl, boolean alt, boolean shift, boolean meta, String keyText) {

	public static HotkeySpec parse(String raw) {
		if (raw == null || raw.isBlank()) {
			return new HotkeySpec(true, true, false, false, "S");
		}
		boolean ctrl = false;
		boolean alt = false;
		boolean shift = false;
		boolean meta = false;
		String key = "S";

		String[] tokens = raw.toUpperCase(Locale.ROOT).split("\\+");
		for (String token : tokens) {
			String t = token.trim();
			switch (t) {
			case "CTRL", "CONTROL" -> ctrl = true;
			case "ALT", "OPTION" -> alt = true;
			case "SHIFT" -> shift = true;
			case "META", "CMD", "COMMAND", "WIN", "SUPER" -> meta = true;
			default -> {
				if (!t.isEmpty()) {
					key = normalizeKeyAlias(t);
				}
			}
			}
		}
		if (!ctrl && !alt && !shift && !meta) {
			ctrl = true;
			alt = true;
		}
		return new HotkeySpec(ctrl, alt, shift, meta, key);
	}

	public static Optional<HotkeySpec> fromAwtKeyEvent(KeyEvent e) {
		int code = e.getKeyCode();
		if (code == KeyEvent.VK_CONTROL || code == KeyEvent.VK_ALT || code == KeyEvent.VK_ALT_GRAPH
				|| code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_META || code == KeyEvent.VK_WINDOWS
				|| code == KeyEvent.VK_CONTEXT_MENU || code == KeyEvent.VK_CAPS_LOCK || code == KeyEvent.VK_NUM_LOCK
				|| code == KeyEvent.VK_SCROLL_LOCK || code == KeyEvent.VK_UNDEFINED) {
			return Optional.empty();
		}
		boolean ctrl = e.isControlDown();
		boolean alt = e.isAltDown();
		boolean shift = e.isShiftDown();
		boolean meta = e.isMetaDown();
		if (!ctrl && !alt && !shift && !meta) {
			return Optional.empty();
		}
		String canonical = canonicalKeyFromAwt(code);
		if (canonical == null || canonical.isBlank()) {
			return Optional.empty();
		}
		return Optional.of(new HotkeySpec(ctrl, alt, shift, meta, canonical));
	}

	public boolean matches(NativeKeyEvent event) {
		int mods = event.getModifiers();
		boolean ctrlDown = (mods & NativeInputEvent.CTRL_MASK) != 0;
		boolean altDown = (mods & NativeInputEvent.ALT_MASK) != 0;
		boolean shiftDown = (mods & NativeInputEvent.SHIFT_MASK) != 0;
		boolean metaDown = (mods & NativeInputEvent.META_MASK) != 0;

		if (ctrl != ctrlDown || alt != altDown || shift != shiftDown || meta != metaDown) {
			return false;
		}
		String pressedKey = canonicalKeyFromNative(event.getKeyCode());
		return keyText.equalsIgnoreCase(pressedKey);
	}

	public String format() {
		List<String> parts = new ArrayList<>();
		if (ctrl)
			parts.add("CTRL");
		if (alt)
			parts.add("ALT");
		if (shift)
			parts.add("SHIFT");
		if (meta)
			parts.add("META");
		parts.add(keyText.toUpperCase(Locale.ROOT));
		return String.join("+", parts);
	}

	private static String normalizeKeyAlias(String token) {
		return switch (token) {
		case "ESC" -> "ESCAPE";
		case "RETURN" -> "ENTER";
		case "DEL" -> "DELETE";
		case "INS" -> "INSERT";
		case "PGUP" -> "PAGE_UP";
		case "PGDN" -> "PAGE_DOWN";
		case "BACKQUOTE", "`" -> "BACK_QUOTE";
		case "-" -> "MINUS";
		case "=" -> "EQUALS";
		case "[" -> "OPEN_BRACKET";
		case "]" -> "CLOSE_BRACKET";
		case "\\" -> "BACK_SLASH";
		case ";" -> "SEMICOLON";
		case "'" -> "QUOTE";
		case "," -> "COMMA";
		case "." -> "PERIOD";
		case "/" -> "SLASH";
		default -> token;
		};
	}

	private static String canonicalKeyFromAwt(int code) {
		if (code >= KeyEvent.VK_A && code <= KeyEvent.VK_Z) {
			return String.valueOf((char) ('A' + (code - KeyEvent.VK_A)));
		}
		if (code >= KeyEvent.VK_0 && code <= KeyEvent.VK_9) {
			return String.valueOf((char) ('0' + (code - KeyEvent.VK_0)));
		}
		if (code >= KeyEvent.VK_F1 && code <= KeyEvent.VK_F12) {
			return "F" + (code - KeyEvent.VK_F1 + 1);
		}
		if (code >= KeyEvent.VK_F13 && code <= KeyEvent.VK_F24) {
			return "F" + (code - KeyEvent.VK_F13 + 13);
		}
		if (code >= KeyEvent.VK_NUMPAD0 && code <= KeyEvent.VK_NUMPAD9) {
			return "NUMPAD" + (code - KeyEvent.VK_NUMPAD0);
		}
		return switch (code) {
		case KeyEvent.VK_SPACE -> "SPACE";
		case KeyEvent.VK_ENTER -> "ENTER";
		case KeyEvent.VK_TAB -> "TAB";
		case KeyEvent.VK_BACK_SPACE -> "BACKSPACE";
		case KeyEvent.VK_DELETE -> "DELETE";
		case KeyEvent.VK_INSERT -> "INSERT";
		case KeyEvent.VK_HOME -> "HOME";
		case KeyEvent.VK_END -> "END";
		case KeyEvent.VK_PAGE_UP -> "PAGE_UP";
		case KeyEvent.VK_PAGE_DOWN -> "PAGE_DOWN";
		case KeyEvent.VK_UP -> "UP";
		case KeyEvent.VK_DOWN -> "DOWN";
		case KeyEvent.VK_LEFT -> "LEFT";
		case KeyEvent.VK_RIGHT -> "RIGHT";
		case KeyEvent.VK_MINUS -> "MINUS";
		case KeyEvent.VK_EQUALS -> "EQUALS";
		case KeyEvent.VK_OPEN_BRACKET -> "OPEN_BRACKET";
		case KeyEvent.VK_CLOSE_BRACKET -> "CLOSE_BRACKET";
		case KeyEvent.VK_BACK_SLASH -> "BACK_SLASH";
		case KeyEvent.VK_SEMICOLON -> "SEMICOLON";
		case KeyEvent.VK_QUOTE -> "QUOTE";
		case KeyEvent.VK_COMMA -> "COMMA";
		case KeyEvent.VK_PERIOD -> "PERIOD";
		case KeyEvent.VK_SLASH -> "SLASH";
		case KeyEvent.VK_BACK_QUOTE -> "BACK_QUOTE";
		case KeyEvent.VK_PAUSE -> "PAUSE";
		case KeyEvent.VK_PRINTSCREEN -> "PRINTSCREEN";
		default -> KeyEvent.getKeyText(code).toUpperCase(Locale.ROOT).replace(' ', '_');
		};
	}

	private static String canonicalKeyFromNative(int vc) {
		return switch (vc) {
		case NativeKeyEvent.VC_A -> "A";
		case NativeKeyEvent.VC_B -> "B";
		case NativeKeyEvent.VC_C -> "C";
		case NativeKeyEvent.VC_D -> "D";
		case NativeKeyEvent.VC_E -> "E";
		case NativeKeyEvent.VC_F -> "F";
		case NativeKeyEvent.VC_G -> "G";
		case NativeKeyEvent.VC_H -> "H";
		case NativeKeyEvent.VC_I -> "I";
		case NativeKeyEvent.VC_J -> "J";
		case NativeKeyEvent.VC_K -> "K";
		case NativeKeyEvent.VC_L -> "L";
		case NativeKeyEvent.VC_M -> "M";
		case NativeKeyEvent.VC_N -> "N";
		case NativeKeyEvent.VC_O -> "O";
		case NativeKeyEvent.VC_P -> "P";
		case NativeKeyEvent.VC_Q -> "Q";
		case NativeKeyEvent.VC_R -> "R";
		case NativeKeyEvent.VC_S -> "S";
		case NativeKeyEvent.VC_T -> "T";
		case NativeKeyEvent.VC_U -> "U";
		case NativeKeyEvent.VC_V -> "V";
		case NativeKeyEvent.VC_W -> "W";
		case NativeKeyEvent.VC_X -> "X";
		case NativeKeyEvent.VC_Y -> "Y";
		case NativeKeyEvent.VC_Z -> "Z";
		case NativeKeyEvent.VC_0 -> "0";
		case NativeKeyEvent.VC_1 -> "1";
		case NativeKeyEvent.VC_2 -> "2";
		case NativeKeyEvent.VC_3 -> "3";
		case NativeKeyEvent.VC_4 -> "4";
		case NativeKeyEvent.VC_5 -> "5";
		case NativeKeyEvent.VC_6 -> "6";
		case NativeKeyEvent.VC_7 -> "7";
		case NativeKeyEvent.VC_8 -> "8";
		case NativeKeyEvent.VC_9 -> "9";
		case NativeKeyEvent.VC_F1 -> "F1";
		case NativeKeyEvent.VC_F2 -> "F2";
		case NativeKeyEvent.VC_F3 -> "F3";
		case NativeKeyEvent.VC_F4 -> "F4";
		case NativeKeyEvent.VC_F5 -> "F5";
		case NativeKeyEvent.VC_F6 -> "F6";
		case NativeKeyEvent.VC_F7 -> "F7";
		case NativeKeyEvent.VC_F8 -> "F8";
		case NativeKeyEvent.VC_F9 -> "F9";
		case NativeKeyEvent.VC_F10 -> "F10";
		case NativeKeyEvent.VC_F11 -> "F11";
		case NativeKeyEvent.VC_F12 -> "F12";
		case NativeKeyEvent.VC_F13 -> "F13";
		case NativeKeyEvent.VC_F14 -> "F14";
		case NativeKeyEvent.VC_F15 -> "F15";
		case NativeKeyEvent.VC_F16 -> "F16";
		case NativeKeyEvent.VC_F17 -> "F17";
		case NativeKeyEvent.VC_F18 -> "F18";
		case NativeKeyEvent.VC_F19 -> "F19";
		case NativeKeyEvent.VC_F20 -> "F20";
		case NativeKeyEvent.VC_F21 -> "F21";
		case NativeKeyEvent.VC_F22 -> "F22";
		case NativeKeyEvent.VC_F23 -> "F23";
		case NativeKeyEvent.VC_F24 -> "F24";
		case NativeKeyEvent.VC_SPACE -> "SPACE";
		case NativeKeyEvent.VC_ENTER -> "ENTER";
		case NativeKeyEvent.VC_TAB -> "TAB";
		case NativeKeyEvent.VC_BACKSPACE -> "BACKSPACE";
		case NativeKeyEvent.VC_DELETE -> "DELETE";
		case NativeKeyEvent.VC_INSERT -> "INSERT";
		case NativeKeyEvent.VC_HOME -> "HOME";
		case NativeKeyEvent.VC_END -> "END";
		case NativeKeyEvent.VC_PAGE_UP -> "PAGE_UP";
		case NativeKeyEvent.VC_PAGE_DOWN -> "PAGE_DOWN";
		case NativeKeyEvent.VC_UP -> "UP";
		case NativeKeyEvent.VC_DOWN -> "DOWN";
		case NativeKeyEvent.VC_LEFT -> "LEFT";
		case NativeKeyEvent.VC_RIGHT -> "RIGHT";
		case NativeKeyEvent.VC_MINUS -> "MINUS";
		case NativeKeyEvent.VC_EQUALS -> "EQUALS";
		case NativeKeyEvent.VC_OPEN_BRACKET -> "OPEN_BRACKET";
		case NativeKeyEvent.VC_CLOSE_BRACKET -> "CLOSE_BRACKET";
		case NativeKeyEvent.VC_BACK_SLASH -> "BACK_SLASH";
		case NativeKeyEvent.VC_SEMICOLON -> "SEMICOLON";
		case NativeKeyEvent.VC_QUOTE -> "QUOTE";
		case NativeKeyEvent.VC_COMMA -> "COMMA";
		case NativeKeyEvent.VC_PERIOD -> "PERIOD";
		case NativeKeyEvent.VC_SLASH -> "SLASH";
		case NativeKeyEvent.VC_BACKQUOTE -> "BACK_QUOTE";
		case NativeKeyEvent.VC_PAUSE -> "PAUSE";
		case NativeKeyEvent.VC_PRINTSCREEN -> "PRINTSCREEN";
		default -> NativeKeyEvent.getKeyText(vc).toUpperCase(Locale.ROOT).replace(' ', '_');
		};
	}
}