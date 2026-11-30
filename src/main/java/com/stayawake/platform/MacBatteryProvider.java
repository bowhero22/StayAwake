package com.stayawake.platform;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;

/**
 * macOS native battery detector using IOKit IOPSCopyPowerSourcesInfo. Verifies
 * CoreFoundation TypeIDs before extracting dictionary values to guarantee
 * native memory safety.
 */
final class MacBatteryProvider implements BatteryProvider {
	private static final Logger logger = LoggerFactory.getLogger(MacBatteryProvider.class);

	private static final int K_CF_STRING_ENCODING_UTF8 = 0x08000100;
	private static final NativeLong K_CF_NUMBER_SINT32_TYPE = new NativeLong(3);

	private interface IOKit extends Library {
		IOKit INSTANCE = Native.load("IOKit", IOKit.class);

		Pointer IOPSCopyPowerSourcesInfo();

		Pointer IOPSCopyPowerSourcesList(Pointer blob);

		Pointer IOPSGetPowerSourceDescription(Pointer blob, Pointer ps);
	}

	private interface CoreFoundation extends Library {
		CoreFoundation INSTANCE = Native.load("CoreFoundation", CoreFoundation.class);

		NativeLong CFGetTypeID(Pointer cf);

		NativeLong CFStringGetTypeID();

		NativeLong CFBooleanGetTypeID();

		NativeLong CFNumberGetTypeID();

		NativeLong CFArrayGetTypeID();

		NativeLong CFDictionaryGetTypeID();

		NativeLong CFArrayGetCount(Pointer array);

		Pointer CFArrayGetValueAtIndex(Pointer array, NativeLong idx);

		Pointer CFDictionaryGetValue(Pointer dict, Pointer key);

		byte CFBooleanGetValue(Pointer boolRef);

		byte CFNumberGetValue(Pointer number, NativeLong theType, IntByReference valuePtr);

		NativeLong CFStringGetLength(Pointer theString);

		NativeLong CFStringGetMaximumSizeForEncoding(NativeLong length, int encoding);

		Pointer CFStringCreateWithBytes(Pointer alloc, byte[] bytes, NativeLong numBytes, int encoding,
				byte isExternalRepresentation);

		byte CFStringGetCString(Pointer theString, byte[] buffer, NativeLong bufferSize, int encoding);

		void CFRelease(Pointer cf);
	}

	@Override
	public BatteryReading read() {
		Pointer blob = null;
		Pointer list = null;
		try {
			blob = IOKit.INSTANCE.IOPSCopyPowerSourcesInfo();
			if (blob == null) {
				return BatteryReading.desktop();
			}
			list = IOKit.INSTANCE.IOPSCopyPowerSourcesList(blob);
			if (list == null
					|| !CoreFoundation.INSTANCE.CFGetTypeID(list).equals(CoreFoundation.INSTANCE.CFArrayGetTypeID())) {
				return BatteryReading.desktop();
			}

			long count = CoreFoundation.INSTANCE.CFArrayGetCount(list).longValue();
			if (count <= 0) {
				return BatteryReading.desktop();
			}

			int batteryCount = 0;
			double percentSum = 0.0;
			boolean anyAc = false;

			for (long i = 0; i < count; i++) {
				Pointer ps = CoreFoundation.INSTANCE.CFArrayGetValueAtIndex(list, new NativeLong(i));
				if (ps == null) {
					continue;
				}
				Pointer desc = IOKit.INSTANCE.IOPSGetPowerSourceDescription(blob, ps);
				if (desc == null || !CoreFoundation.INSTANCE.CFGetTypeID(desc)
						.equals(CoreFoundation.INSTANCE.CFDictionaryGetTypeID())) {
					continue;
				}

				if (!"InternalBattery".equals(readDictString(desc, "Type"))) {
					continue;
				}
				if (Boolean.FALSE.equals(readDictBoolean(desc, "Is Present"))) {
					continue;
				}

				Integer current = readDictInt(desc, "Current Capacity");
				Integer max = readDictInt(desc, "Max Capacity");
				if (current == null) {
					continue;
				}

				double pct = (max != null && max > 0) ? (current * 100.0) / max : current;
				percentSum += Math.clamp(pct, 0.0, 100.0);
				batteryCount++;

				if ("AC Power".equals(readDictString(desc, "Power Source State"))) {
					anyAc = true;
				}
			}

			if (batteryCount == 0) {
				return BatteryReading.desktop();
			}
			int avgLevel = (int) Math.round(percentSum / batteryCount);
			return new BatteryReading(true, Math.clamp(avgLevel, 0, 100), anyAc);
		} catch (Throwable t) {
			logger.warn("macOS IOKit battery check failed, assuming AC desktop", t);
			return BatteryReading.desktop();
		} finally {
			if (list != null) {
				CoreFoundation.INSTANCE.CFRelease(list);
			}
			if (blob != null) {
				CoreFoundation.INSTANCE.CFRelease(blob);
			}
		}
	}

	private static Pointer createCFString(String value) {
		byte[] utf8 = value.getBytes(StandardCharsets.UTF_8);
		return CoreFoundation.INSTANCE.CFStringCreateWithBytes(Pointer.NULL, utf8, new NativeLong(utf8.length),
				K_CF_STRING_ENCODING_UTF8, (byte) 0);
	}

	private static String readDictString(Pointer dict, String key) {
		Pointer cfKey = createCFString(key);
		if (cfKey == null) {
			return null;
		}
		try {
			Pointer val = CoreFoundation.INSTANCE.CFDictionaryGetValue(dict, cfKey);
			if (val == null
					|| !CoreFoundation.INSTANCE.CFGetTypeID(val).equals(CoreFoundation.INSTANCE.CFStringGetTypeID())) {
				return null;
			}
			NativeLong length = CoreFoundation.INSTANCE.CFStringGetLength(val);
			int maxBytes = Math.max(64, CoreFoundation.INSTANCE
					.CFStringGetMaximumSizeForEncoding(length, K_CF_STRING_ENCODING_UTF8).intValue() + 1);
			byte[] buf = new byte[maxBytes];
			if (CoreFoundation.INSTANCE.CFStringGetCString(val, buf, new NativeLong(buf.length),
					K_CF_STRING_ENCODING_UTF8) == 0) {
				return null;
			}
			int len = 0;
			while (len < buf.length && buf[len] != 0) {
				len++;
			}
			return new String(buf, 0, len, StandardCharsets.UTF_8);
		} finally {
			CoreFoundation.INSTANCE.CFRelease(cfKey);
		}
	}

	private static Boolean readDictBoolean(Pointer dict, String key) {
		Pointer cfKey = createCFString(key);
		if (cfKey == null) {
			return null;
		}
		try {
			Pointer val = CoreFoundation.INSTANCE.CFDictionaryGetValue(dict, cfKey);
			if (val == null
					|| !CoreFoundation.INSTANCE.CFGetTypeID(val).equals(CoreFoundation.INSTANCE.CFBooleanGetTypeID())) {
				return null;
			}
			return CoreFoundation.INSTANCE.CFBooleanGetValue(val) != 0;
		} finally {
			CoreFoundation.INSTANCE.CFRelease(cfKey);
		}
	}

	private static Integer readDictInt(Pointer dict, String key) {
		Pointer cfKey = createCFString(key);
		if (cfKey == null) {
			return null;
		}
		try {
			Pointer val = CoreFoundation.INSTANCE.CFDictionaryGetValue(dict, cfKey);
			if (val == null
					|| !CoreFoundation.INSTANCE.CFGetTypeID(val).equals(CoreFoundation.INSTANCE.CFNumberGetTypeID())) {
				return null;
			}
			IntByReference out = new IntByReference();
			boolean ok = CoreFoundation.INSTANCE.CFNumberGetValue(val, K_CF_NUMBER_SINT32_TYPE, out) != 0;
			return ok ? out.getValue() : null;
		} finally {
			CoreFoundation.INSTANCE.CFRelease(cfKey);
		}
	}
}