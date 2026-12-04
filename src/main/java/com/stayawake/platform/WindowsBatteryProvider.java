package com.stayawake.platform;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Windows native battery detector using Kernel32.GetSystemPowerStatus via FFM.
 */
final class WindowsBatteryProvider implements BatteryProvider {
	private static final Logger logger = LoggerFactory.getLogger(WindowsBatteryProvider.class);

	private static final int AC_LINE_OFFLINE = 0;
	private static final int BATTERY_FLAG_NO_SYSTEM_BATTERY = 0x80;
	private static final int BATTERY_FLAG_UNKNOWN = 0xFF;
	private static final int BATTERY_PERCENTAGE_UNKNOWN = 0xFF;

	private final AtomicBoolean linkageLogged = new AtomicBoolean(false);

	private static final class NativeBindings {
		private static final StructLayout SYSTEM_POWER_STATUS_LAYOUT = MemoryLayout.structLayout(
				ValueLayout.JAVA_BYTE.withName("ACLineStatus"), ValueLayout.JAVA_BYTE.withName("BatteryFlag"),
				ValueLayout.JAVA_BYTE.withName("BatteryLifePercent"),
				ValueLayout.JAVA_BYTE.withName("SystemStatusFlag"), ValueLayout.JAVA_INT.withName("BatteryLifeTime"),
				ValueLayout.JAVA_INT.withName("BatteryFullLifeTime"));

		private static final VarHandle AC_LINE_STATUS_VH = SYSTEM_POWER_STATUS_LAYOUT
				.varHandle(MemoryLayout.PathElement.groupElement("ACLineStatus"));
		private static final VarHandle BATTERY_FLAG_VH = SYSTEM_POWER_STATUS_LAYOUT
				.varHandle(MemoryLayout.PathElement.groupElement("BatteryFlag"));
		private static final VarHandle BATTERY_LIFE_PERCENT_VH = SYSTEM_POWER_STATUS_LAYOUT
				.varHandle(MemoryLayout.PathElement.groupElement("BatteryLifePercent"));

		private static final StructLayout CAPTURED_STATE_LAYOUT = Linker.Option.captureStateLayout();
		private static final VarHandle GET_LAST_ERROR_VH = CAPTURED_STATE_LAYOUT
				.varHandle(MemoryLayout.PathElement.groupElement("GetLastError"));
		private static final MethodHandle GET_SYSTEM_POWER_STATUS;

		static {
			try {
				SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
				MemorySegment symbol = kernel32.find("GetSystemPowerStatus")
						.orElseThrow(() -> new UnsatisfiedLinkError("Symbol not found: GetSystemPowerStatus"));
				Linker.Option captureLastError = Linker.Option.captureCallState("GetLastError");
				GET_SYSTEM_POWER_STATUS = Linker.nativeLinker().downcallHandle(symbol,
						FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS), captureLastError);
			} catch (IllegalArgumentException e) {
				throw (UnsatisfiedLinkError) new UnsatisfiedLinkError("Failed to load kernel32").initCause(e);
			}
		}

		static int getSystemPowerStatus(MemorySegment capturedState, MemorySegment statusBuf) {
			try {
				return (int) GET_SYSTEM_POWER_STATUS.invokeExact(capturedState, statusBuf);
			} catch (Throwable t) {
				if (t instanceof RuntimeException re) {
					throw re;
				}
				if (t instanceof Error err) {
					throw err;
				}
				throw new RuntimeException(t);
			}
		}

		static int getLastError(MemorySegment capturedState) {
			return (int) GET_LAST_ERROR_VH.get(capturedState, 0L);
		}
	}

	@Override
	public BatteryReading read() {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment capturedState = arena.allocate(NativeBindings.CAPTURED_STATE_LAYOUT);
			MemorySegment statusBuf = arena.allocate(NativeBindings.SYSTEM_POWER_STATUS_LAYOUT);

			if (NativeBindings.getSystemPowerStatus(capturedState, statusBuf) == 0) {
				logger.warn("GetSystemPowerStatus failed: lastError={}", NativeBindings.getLastError(capturedState));
				return BatteryReading.desktop();
			}

			int acLine = Byte.toUnsignedInt((byte) NativeBindings.AC_LINE_STATUS_VH.get(statusBuf, 0L));
			int flag = Byte.toUnsignedInt((byte) NativeBindings.BATTERY_FLAG_VH.get(statusBuf, 0L));
			int percent = Byte.toUnsignedInt((byte) NativeBindings.BATTERY_LIFE_PERCENT_VH.get(statusBuf, 0L));

			boolean noBattery = (flag & BATTERY_FLAG_NO_SYSTEM_BATTERY) != 0 || flag == BATTERY_FLAG_UNKNOWN
					|| percent == BATTERY_PERCENTAGE_UNKNOWN || percent > 100;
			if (noBattery) {
				return BatteryReading.desktop();
			}

			boolean acConnected = (acLine != AC_LINE_OFFLINE);
			return new BatteryReading(true, percent, acConnected);
		} catch (LinkageError e) {
			if (linkageLogged.compareAndSet(false, true)) {
				logger.error("Windows native battery linkage failed permanently, assuming AC desktop", e);
			}
			return BatteryReading.desktop();
		} catch (Throwable t) {
			logger.warn("Windows native battery check failed, assuming AC desktop", t);
			return BatteryReading.desktop();
		}
	}
}