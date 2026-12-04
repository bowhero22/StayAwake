package com.stayawake.platform;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * macOS native battery detector using IOKit IOPSCopyPowerSourcesInfo via FFM.
 * Verifies CoreFoundation TypeIDs before extracting dictionary values to
 * guarantee native memory safety.
 */
final class MacBatteryProvider implements BatteryProvider {
	private static final Logger logger = LoggerFactory.getLogger(MacBatteryProvider.class);

	private static final int K_CF_STRING_ENCODING_UTF8 = 0x08000100;
	private static final long K_CF_NUMBER_SINT32_TYPE = 3L;

	private final AtomicBoolean linkageLogged = new AtomicBoolean(false);

	private static final class NativeBindings {
		private static final String CF_FRAMEWORK = "/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation";
		private static final String IOKIT_FRAMEWORK = "/System/Library/Frameworks/IOKit.framework/IOKit";

		private static final MethodHandle IOPS_COPY_POWER_SOURCES_INFO;
		private static final MethodHandle IOPS_COPY_POWER_SOURCES_LIST;
		private static final MethodHandle IOPS_GET_POWER_SOURCE_DESCRIPTION;

		private static final MethodHandle CF_GET_TYPE_ID;
		private static final MethodHandle CF_ARRAY_GET_COUNT;
		private static final MethodHandle CF_ARRAY_GET_VALUE_AT_INDEX;
		private static final MethodHandle CF_DICTIONARY_GET_VALUE;
		private static final MethodHandle CF_BOOLEAN_GET_VALUE;
		private static final MethodHandle CF_NUMBER_GET_VALUE;
		private static final MethodHandle CF_STRING_GET_LENGTH;
		private static final MethodHandle CF_STRING_GET_MAX_SIZE_FOR_ENCODING;
		private static final MethodHandle CF_STRING_CREATE_WITH_BYTES;
		private static final MethodHandle CF_STRING_GET_C_STRING;
		private static final MethodHandle CF_RELEASE;

		private static final long CF_STRING_TYPE_ID;
		private static final long CF_BOOLEAN_TYPE_ID;
		private static final long CF_NUMBER_TYPE_ID;
		private static final long CF_ARRAY_TYPE_ID;
		private static final long CF_DICTIONARY_TYPE_ID;

		// Pre-allocated CoreFoundation dictionary keys reused across polls
		private static final MemorySegment KEY_TYPE;
		private static final MemorySegment KEY_IS_PRESENT;
		private static final MemorySegment KEY_CURRENT_CAPACITY;
		private static final MemorySegment KEY_MAX_CAPACITY;
		private static final MemorySegment KEY_POWER_SOURCE_STATE;

		static {
			try {
				Linker linker = Linker.nativeLinker();
				SymbolLookup cf = SymbolLookup.libraryLookup(CF_FRAMEWORK, Arena.global());
				SymbolLookup iokit = SymbolLookup.libraryLookup(IOKIT_FRAMEWORK, Arena.global());

				IOPS_COPY_POWER_SOURCES_INFO = downcall(linker, iokit, "IOPSCopyPowerSourcesInfo",
						FunctionDescriptor.of(ValueLayout.ADDRESS));

				IOPS_COPY_POWER_SOURCES_LIST = downcall(linker, iokit, "IOPSCopyPowerSourcesList",
						FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS));

				IOPS_GET_POWER_SOURCE_DESCRIPTION = downcall(linker, iokit, "IOPSGetPowerSourceDescription",
						FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));

				CF_GET_TYPE_ID = downcall(linker, cf, "CFGetTypeID",
						FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));

				CF_STRING_TYPE_ID = invokeTypeId(
						downcall(linker, cf, "CFStringGetTypeID", FunctionDescriptor.of(ValueLayout.JAVA_LONG)));
				CF_BOOLEAN_TYPE_ID = invokeTypeId(
						downcall(linker, cf, "CFBooleanGetTypeID", FunctionDescriptor.of(ValueLayout.JAVA_LONG)));
				CF_NUMBER_TYPE_ID = invokeTypeId(
						downcall(linker, cf, "CFNumberGetTypeID", FunctionDescriptor.of(ValueLayout.JAVA_LONG)));
				CF_ARRAY_TYPE_ID = invokeTypeId(
						downcall(linker, cf, "CFArrayGetTypeID", FunctionDescriptor.of(ValueLayout.JAVA_LONG)));
				CF_DICTIONARY_TYPE_ID = invokeTypeId(
						downcall(linker, cf, "CFDictionaryGetTypeID", FunctionDescriptor.of(ValueLayout.JAVA_LONG)));

				CF_ARRAY_GET_COUNT = downcall(linker, cf, "CFArrayGetCount",
						FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));

				CF_ARRAY_GET_VALUE_AT_INDEX = downcall(linker, cf, "CFArrayGetValueAtIndex",
						FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));

				CF_DICTIONARY_GET_VALUE = downcall(linker, cf, "CFDictionaryGetValue",
						FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));

				CF_BOOLEAN_GET_VALUE = downcall(linker, cf, "CFBooleanGetValue",
						FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS));

				CF_NUMBER_GET_VALUE = downcall(linker, cf, "CFNumberGetValue", FunctionDescriptor
						.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));

				CF_STRING_GET_LENGTH = downcall(linker, cf, "CFStringGetLength",
						FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));

				CF_STRING_GET_MAX_SIZE_FOR_ENCODING = downcall(linker, cf, "CFStringGetMaximumSizeForEncoding",
						FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT));

				CF_STRING_CREATE_WITH_BYTES = downcall(linker, cf, "CFStringCreateWithBytes",
						FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
								ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT, ValueLayout.JAVA_BYTE));

				CF_STRING_GET_C_STRING = downcall(linker, cf, "CFStringGetCString",
						FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
								ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT));

				CF_RELEASE = downcall(linker, cf, "CFRelease", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));

				try (Arena arena = Arena.ofConfined()) {
					KEY_TYPE = createStaticCFString(arena, "Type");
					KEY_IS_PRESENT = createStaticCFString(arena, "Is Present");
					KEY_CURRENT_CAPACITY = createStaticCFString(arena, "Current Capacity");
					KEY_MAX_CAPACITY = createStaticCFString(arena, "Max Capacity");
					KEY_POWER_SOURCE_STATE = createStaticCFString(arena, "Power Source State");
				}
			} catch (IllegalArgumentException e) {
				throw (UnsatisfiedLinkError) new UnsatisfiedLinkError("Failed to load macOS frameworks").initCause(e);
			}
		}

		private static MethodHandle downcall(Linker linker, SymbolLookup lookup, String name,
				FunctionDescriptor descriptor) {
			MemorySegment symbol = lookup.find(name)
					.orElseThrow(() -> new UnsatisfiedLinkError("Symbol not found: " + name));
			return linker.downcallHandle(symbol, descriptor);
		}

		private static long invokeTypeId(MethodHandle handle) {
			try {
				return (long) handle.invokeExact();
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		private static MemorySegment createStaticCFString(Arena arena, String value) {
			byte[] utf8 = value.getBytes(StandardCharsets.UTF_8);
			MemorySegment bytesSeg = arena.allocateFrom(ValueLayout.JAVA_BYTE, utf8);
			MemorySegment ref = cfStringCreateWithBytes(MemorySegment.NULL, bytesSeg, utf8.length,
					K_CF_STRING_ENCODING_UTF8, (byte) 0);
			if (isNull(ref)) {
				throw new UnsatisfiedLinkError("CFStringCreateWithBytes returned null for key=" + value);
			}
			return ref;
		}

		static MemorySegment iopsCopyPowerSourcesInfo() {
			try {
				return (MemorySegment) IOPS_COPY_POWER_SOURCES_INFO.invokeExact();
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static MemorySegment iopsCopyPowerSourcesList(MemorySegment blob) {
			try {
				return (MemorySegment) IOPS_COPY_POWER_SOURCES_LIST.invokeExact(blob);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static MemorySegment iopsGetPowerSourceDescription(MemorySegment blob, MemorySegment ps) {
			try {
				return (MemorySegment) IOPS_GET_POWER_SOURCE_DESCRIPTION.invokeExact(blob, ps);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static long cfGetTypeId(MemorySegment cf) {
			try {
				return (long) CF_GET_TYPE_ID.invokeExact(cf);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static long cfArrayGetCount(MemorySegment array) {
			try {
				return (long) CF_ARRAY_GET_COUNT.invokeExact(array);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static MemorySegment cfArrayGetValueAtIndex(MemorySegment array, long idx) {
			try {
				return (MemorySegment) CF_ARRAY_GET_VALUE_AT_INDEX.invokeExact(array, idx);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static MemorySegment cfDictionaryGetValue(MemorySegment dict, MemorySegment key) {
			try {
				return (MemorySegment) CF_DICTIONARY_GET_VALUE.invokeExact(dict, key);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static byte cfBooleanGetValue(MemorySegment boolRef) {
			try {
				return (byte) CF_BOOLEAN_GET_VALUE.invokeExact(boolRef);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static byte cfNumberGetValue(MemorySegment number, long theType, MemorySegment valuePtr) {
			try {
				return (byte) CF_NUMBER_GET_VALUE.invokeExact(number, theType, valuePtr);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static long cfStringGetLength(MemorySegment theString) {
			try {
				return (long) CF_STRING_GET_LENGTH.invokeExact(theString);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static long cfStringGetMaximumSizeForEncoding(long length, int encoding) {
			try {
				return (long) CF_STRING_GET_MAX_SIZE_FOR_ENCODING.invokeExact(length, encoding);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static MemorySegment cfStringCreateWithBytes(MemorySegment alloc, MemorySegment bytes, long numBytes,
				int encoding, byte isExternalRepresentation) {
			try {
				return (MemorySegment) CF_STRING_CREATE_WITH_BYTES.invokeExact(alloc, bytes, numBytes, encoding,
						isExternalRepresentation);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static byte cfStringGetCString(MemorySegment theString, MemorySegment buffer, long bufferSize, int encoding) {
			try {
				return (byte) CF_STRING_GET_C_STRING.invokeExact(theString, buffer, bufferSize, encoding);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static void cfRelease(MemorySegment cf) {
			try {
				CF_RELEASE.invokeExact(cf);
			} catch (Throwable t) {
				throw propagate(t);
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

	@Override
	public BatteryReading read() {
		MemorySegment blob = MemorySegment.NULL;
		MemorySegment list = MemorySegment.NULL;
		try {
			blob = NativeBindings.iopsCopyPowerSourcesInfo();
			if (isNull(blob)) {
				return BatteryReading.desktop();
			}
			list = NativeBindings.iopsCopyPowerSourcesList(blob);
			if (isNull(list) || NativeBindings.cfGetTypeId(list) != NativeBindings.CF_ARRAY_TYPE_ID) {
				return BatteryReading.desktop();
			}

			long count = NativeBindings.cfArrayGetCount(list);
			if (count <= 0L) {
				return BatteryReading.desktop();
			}

			int batteryCount = 0;
			double percentSum = 0.0;
			boolean anyAc = false;

			for (long i = 0; i < count; i++) {
				MemorySegment ps = NativeBindings.cfArrayGetValueAtIndex(list, i);
				if (isNull(ps)) {
					continue;
				}
				MemorySegment desc = NativeBindings.iopsGetPowerSourceDescription(blob, ps);
				if (isNull(desc) || NativeBindings.cfGetTypeId(desc) != NativeBindings.CF_DICTIONARY_TYPE_ID) {
					continue;
				}

				if (!"InternalBattery".equals(readDictString(desc, NativeBindings.KEY_TYPE))) {
					continue;
				}
				if (Boolean.FALSE.equals(readDictBoolean(desc, NativeBindings.KEY_IS_PRESENT))) {
					continue;
				}

				Integer current = readDictInt(desc, NativeBindings.KEY_CURRENT_CAPACITY);
				Integer max = readDictInt(desc, NativeBindings.KEY_MAX_CAPACITY);
				if (current == null) {
					continue;
				}

				double pct = (max != null && max > 0) ? (current * 100.0) / max : current;
				percentSum += Math.clamp(pct, 0.0, 100.0);
				batteryCount++;

				if ("AC Power".equals(readDictString(desc, NativeBindings.KEY_POWER_SOURCE_STATE))) {
					anyAc = true;
				}
			}

			if (batteryCount == 0) {
				return BatteryReading.desktop();
			}
			int avgLevel = (int) Math.round(percentSum / batteryCount);
			return new BatteryReading(true, Math.clamp(avgLevel, 0, 100), anyAc);
		} catch (LinkageError e) {
			if (linkageLogged.compareAndSet(false, true)) {
				logger.error("macOS IOKit battery linkage failed permanently, assuming AC desktop", e);
			}
			return BatteryReading.desktop();
		} catch (Throwable t) {
			logger.warn("macOS IOKit battery check failed, assuming AC desktop", t);
			return BatteryReading.desktop();
		} finally {
			if (!isNull(list)) {
				NativeBindings.cfRelease(list);
			}
			if (!isNull(blob)) {
				NativeBindings.cfRelease(blob);
			}
		}
	}

	private static String readDictString(MemorySegment dict, MemorySegment cfKey) {
		MemorySegment val = NativeBindings.cfDictionaryGetValue(dict, cfKey);
		if (isNull(val) || NativeBindings.cfGetTypeId(val) != NativeBindings.CF_STRING_TYPE_ID) {
			return null;
		}
		long length = NativeBindings.cfStringGetLength(val);
		long maxBytes = Math.max(64L,
				NativeBindings.cfStringGetMaximumSizeForEncoding(length, K_CF_STRING_ENCODING_UTF8) + 1L);
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment buf = arena.allocate(maxBytes);
			if (NativeBindings.cfStringGetCString(val, buf, maxBytes, K_CF_STRING_ENCODING_UTF8) == 0) {
				return null;
			}
			return buf.getString(0L, StandardCharsets.UTF_8);
		}
	}

	private static Boolean readDictBoolean(MemorySegment dict, MemorySegment cfKey) {
		MemorySegment val = NativeBindings.cfDictionaryGetValue(dict, cfKey);
		if (isNull(val) || NativeBindings.cfGetTypeId(val) != NativeBindings.CF_BOOLEAN_TYPE_ID) {
			return null;
		}
		return NativeBindings.cfBooleanGetValue(val) != 0;
	}

	private static Integer readDictInt(MemorySegment dict, MemorySegment cfKey) {
		MemorySegment val = NativeBindings.cfDictionaryGetValue(dict, cfKey);
		if (isNull(val) || NativeBindings.cfGetTypeId(val) != NativeBindings.CF_NUMBER_TYPE_ID) {
			return null;
		}
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment out = arena.allocate(ValueLayout.JAVA_INT);
			boolean ok = NativeBindings.cfNumberGetValue(val, K_CF_NUMBER_SINT32_TYPE, out) != 0;
			return ok ? out.get(ValueLayout.JAVA_INT, 0L) : null;
		}
	}

	private static boolean isNull(MemorySegment seg) {
		return seg == null || seg.equals(MemorySegment.NULL);
	}
}