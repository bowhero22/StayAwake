package com.stayawake.platform;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * macOS native implementation calling IOKit IOPMAssertionCreateWithName /
 * IOPMAssertionRelease via FFM. Holds both PreventUserIdleDisplaySleep and
 * PreventUserIdleSystemSleep assertions (equivalent to 'caffeinate -di').
 */
public final class MacSleepPreventer implements SleepPreventer {
	private static final Logger logger = LoggerFactory.getLogger(MacSleepPreventer.class);

	private static final int K_IO_RETURN_SUCCESS = 0;
	private static final int K_IOPM_ASSERTION_LEVEL_ON = 255;
	private static final int K_CF_STRING_ENCODING_UTF8 = 0x08000100;

	private static final String ASSERTION_TYPE_DISPLAY_SLEEP = "PreventUserIdleDisplaySleep";
	private static final String ASSERTION_TYPE_SYSTEM_SLEEP = "PreventUserIdleSystemSleep";
	private static final String ASSERTION_REASON = "StayAwake user active session";

	private Integer displayAssertionId;
	private Integer systemAssertionId;

	private static final class NativeBindings {
		private static final String CF_FRAMEWORK = "/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation";
		private static final String IOKIT_FRAMEWORK = "/System/Library/Frameworks/IOKit.framework/IOKit";

		private static final MethodHandle CF_STRING_CREATE_WITH_BYTES;
		private static final MethodHandle CF_RELEASE;
		private static final MethodHandle IOPM_ASSERTION_CREATE_WITH_NAME;
		private static final MethodHandle IOPM_ASSERTION_RELEASE;

		static {
			try {
				Linker linker = Linker.nativeLinker();
				SymbolLookup cf = SymbolLookup.libraryLookup(CF_FRAMEWORK, Arena.global());
				SymbolLookup iokit = SymbolLookup.libraryLookup(IOKIT_FRAMEWORK, Arena.global());

				CF_STRING_CREATE_WITH_BYTES = downcall(linker, cf, "CFStringCreateWithBytes",
						FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
								ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT, ValueLayout.JAVA_BYTE));

				CF_RELEASE = downcall(linker, cf, "CFRelease", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));

				IOPM_ASSERTION_CREATE_WITH_NAME = downcall(linker, iokit, "IOPMAssertionCreateWithName",
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT,
								ValueLayout.ADDRESS, ValueLayout.ADDRESS));

				IOPM_ASSERTION_RELEASE = downcall(linker, iokit, "IOPMAssertionRelease",
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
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

		static MemorySegment cfStringCreateWithBytes(MemorySegment alloc, MemorySegment bytes, long numBytes,
				int encoding, byte isExternalRepresentation) {
			try {
				return (MemorySegment) CF_STRING_CREATE_WITH_BYTES.invokeExact(alloc, bytes, numBytes, encoding,
						isExternalRepresentation);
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

		static int iopmAssertionCreateWithName(MemorySegment assertionType, int assertionLevel,
				MemorySegment assertionName, MemorySegment assertionIdPtr) {
			try {
				return (int) IOPM_ASSERTION_CREATE_WITH_NAME.invokeExact(assertionType, assertionLevel, assertionName,
						assertionIdPtr);
			} catch (Throwable t) {
				throw propagate(t);
			}
		}

		static int iopmAssertionRelease(int assertionId) {
			try {
				return (int) IOPM_ASSERTION_RELEASE.invokeExact(assertionId);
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
	public String getStrategyName() {
		return "macOS-IOKit-IOPMAssertion";
	}

	@Override
	public synchronized void preventSleep() {
		if (displayAssertionId != null && systemAssertionId != null) {
			return;
		}

		Integer createdDisplayId = displayAssertionId;
		try {
			if (createdDisplayId == null) {
				createdDisplayId = createAssertion(ASSERTION_TYPE_DISPLAY_SLEEP, ASSERTION_REASON);
				displayAssertionId = createdDisplayId;
			}
			if (systemAssertionId == null) {
				systemAssertionId = createAssertion(ASSERTION_TYPE_SYSTEM_SLEEP, ASSERTION_REASON);
			}
			logger.debug("macOS IOKit assertions acquired: displayAssertionId={}, systemAssertionId={}",
					displayAssertionId, systemAssertionId);
		} catch (Throwable t) {
			// Roll back partial assertion if acquiring the second assertion fails
			if (createdDisplayId != null && systemAssertionId == null) {
				releaseAssertionSilently(createdDisplayId, ASSERTION_TYPE_DISPLAY_SLEEP);
				displayAssertionId = null;
			}
			throw t;
		}
	}

	@Override
	public synchronized void allowSleep() {
		Integer sysId = systemAssertionId;
		Integer dispId = displayAssertionId;
		systemAssertionId = null;
		displayAssertionId = null;

		if (sysId != null) {
			releaseAssertionSilently(sysId, ASSERTION_TYPE_SYSTEM_SLEEP);
		}
		if (dispId != null) {
			releaseAssertionSilently(dispId, ASSERTION_TYPE_DISPLAY_SLEEP);
		}
	}

	private int createAssertion(String assertionType, String assertionName) {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment typeRef = MemorySegment.NULL;
			MemorySegment nameRef = MemorySegment.NULL;
			try {
				typeRef = toCFString(arena, assertionType);
				nameRef = toCFString(arena, assertionName);

				MemorySegment idPtr = arena.allocate(ValueLayout.JAVA_INT);
				int kr = NativeBindings.iopmAssertionCreateWithName(typeRef, K_IOPM_ASSERTION_LEVEL_ON, nameRef, idPtr);
				if (kr != K_IO_RETURN_SUCCESS) {
					throw new IllegalStateException(String
							.format("IOPMAssertionCreateWithName failed: type=%s, ioReturn=0x%08X", assertionType, kr));
				}
				return idPtr.get(ValueLayout.JAVA_INT, 0L);
			} finally {
				releaseCFType(nameRef);
				releaseCFType(typeRef);
			}
		}
	}

	private void releaseAssertionSilently(int assertionId, String assertionType) {
		try {
			int kr = NativeBindings.iopmAssertionRelease(assertionId);
			if (kr == K_IO_RETURN_SUCCESS) {
				logger.debug("macOS IOKit assertion released: type={}, assertionId={}", assertionType, assertionId);
			} else {
				logger.warn("IOPMAssertionRelease returned non-zero status: type={}, assertionId={}, ioReturn=0x{}",
						assertionType, assertionId, Integer.toHexString(kr));
			}
		} catch (Throwable t) {
			logger.error("IOPMAssertionRelease failed: type={}, assertionId={}", assertionType, assertionId, t);
		}
	}

	private static MemorySegment toCFString(Arena arena, String value) {
		byte[] utf8 = value.getBytes(StandardCharsets.UTF_8);
		MemorySegment bytesSeg = arena.allocateFrom(ValueLayout.JAVA_BYTE, utf8);
		MemorySegment ref = NativeBindings.cfStringCreateWithBytes(MemorySegment.NULL, bytesSeg, utf8.length,
				K_CF_STRING_ENCODING_UTF8, (byte) 0);
		if (ref == null || ref.equals(MemorySegment.NULL)) {
			throw new IllegalStateException("CFStringCreateWithBytes returned null for value=" + value);
		}
		return ref;
	}

	private static void releaseCFType(MemorySegment ref) {
		if (ref != null && !ref.equals(MemorySegment.NULL)) {
			NativeBindings.cfRelease(ref);
		}
	}
}