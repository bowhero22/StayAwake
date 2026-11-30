package com.stayawake.platform;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.PointerType;
import com.sun.jna.ptr.IntByReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;

/**
 * macOS native implementation calling IOKit IOPMAssertionCreateWithName /
 * IOPMAssertionRelease via JNA. Holds both PreventUserIdleDisplaySleep and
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

	public static class CFTypeRef extends PointerType {
		public CFTypeRef() {
			super();
		}

		public CFTypeRef(Pointer p) {
			super(p);
		}
	}

	public static final class CFStringRef extends CFTypeRef {
		public CFStringRef() {
			super();
		}

		public CFStringRef(Pointer p) {
			super(p);
		}
	}

	private interface CoreFoundationLibrary extends Library {
		CoreFoundationLibrary INSTANCE = Native.load("CoreFoundation", CoreFoundationLibrary.class);

		CFStringRef CFStringCreateWithBytes(Pointer alloc, byte[] bytes, NativeLong numBytes, int encoding,
				byte isExternalRepresentation);

		void CFRelease(CFTypeRef cf);
	}

	private interface IOKitLibrary extends Library {
		IOKitLibrary INSTANCE = Native.load("IOKit", IOKitLibrary.class);

		int IOPMAssertionCreateWithName(CFStringRef assertionType, int assertionLevel, CFStringRef assertionName,
				IntByReference assertionId);

		int IOPMAssertionRelease(int assertionId);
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
		CFStringRef typeRef = null;
		CFStringRef nameRef = null;
		try {
			typeRef = toCFString(assertionType);
			nameRef = toCFString(assertionName);

			IntByReference idRef = new IntByReference();
			int kr = IOKitLibrary.INSTANCE.IOPMAssertionCreateWithName(typeRef, K_IOPM_ASSERTION_LEVEL_ON, nameRef,
					idRef);
			if (kr != K_IO_RETURN_SUCCESS) {
				throw new IllegalStateException(String
						.format("IOPMAssertionCreateWithName failed: type=%s, ioReturn=0x%08X", assertionType, kr));
			}
			return idRef.getValue();
		} finally {
			releaseCFType(nameRef);
			releaseCFType(typeRef);
		}
	}

	private void releaseAssertionSilently(int assertionId, String assertionType) {
		try {
			int kr = IOKitLibrary.INSTANCE.IOPMAssertionRelease(assertionId);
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

	private static CFStringRef toCFString(String value) {
		byte[] utf8 = value.getBytes(StandardCharsets.UTF_8);
		CFStringRef ref = CoreFoundationLibrary.INSTANCE.CFStringCreateWithBytes(Pointer.NULL, utf8,
				new NativeLong(utf8.length), K_CF_STRING_ENCODING_UTF8, (byte) 0);
		if (ref == null || ref.getPointer() == null) {
			throw new IllegalStateException("CFStringCreateWithBytes returned null for value=" + value);
		}
		return ref;
	}

	private static void releaseCFType(CFTypeRef ref) {
		if (ref != null && ref.getPointer() != null) {
			CoreFoundationLibrary.INSTANCE.CFRelease(ref);
		}
	}
}