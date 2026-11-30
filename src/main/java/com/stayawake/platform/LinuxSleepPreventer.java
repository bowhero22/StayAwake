package com.stayawake.platform;

import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Linux native implementation using systemd-inhibit to block idle and sleep
 * targets. Binds inhibitor lifetime to an open stdin pipe so even SIGKILL or a
 * JVM crash immediately closes the pipe and releases the OS sleep lock.
 */
public final class LinuxSleepPreventer implements SleepPreventer {
	private static final Logger logger = LoggerFactory.getLogger(LinuxSleepPreventer.class);

	private Process inhibitProcess;
	private OutputStream keepAlivePipe;

	@Override
	public String getStrategyName() {
		return "Linux-systemd-inhibit";
	}

	@Override
	public synchronized void preventSleep() throws IOException, InterruptedException {
		if (inhibitProcess != null && inhibitProcess.isAlive()) {
			return;
		}
		ProcessBuilder pb = new ProcessBuilder("systemd-inhibit", "--what=idle:sleep", "--who=StayAwake",
				"--why=User requested stay awake", "--mode=block", "sh", "-c", "exec cat >/dev/null");
		pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
		pb.redirectError(ProcessBuilder.Redirect.DISCARD);
		Process proc = pb.start();

		// Brief check to confirm systemd-inhibit did not exit immediately with an error
		if (proc.waitFor(250, TimeUnit.MILLISECONDS)) {
			int code = proc.exitValue();
			throw new IOException("systemd-inhibit exited immediately with code=" + code);
		}
		inhibitProcess = proc;
		keepAlivePipe = proc.getOutputStream();
		logger.debug("Linux systemd-inhibit started: childPid={}", proc.pid());
	}

	@Override
	public synchronized void allowSleep() {
		OutputStream pipe = keepAlivePipe;
		keepAlivePipe = null;
		if (pipe != null) {
			try {
				pipe.close();
			} catch (IOException ignored) {
			}
		}

		Process proc = inhibitProcess;
		inhibitProcess = null;
		if (proc == null) {
			return;
		}
		if (proc.isAlive()) {
			try {
				if (!proc.waitFor(500, TimeUnit.MILLISECONDS)) {
					proc.descendants().forEach(ProcessHandle::destroy);
					proc.destroy();
					if (!proc.waitFor(1500, TimeUnit.MILLISECONDS)) {
						proc.destroyForcibly();
					}
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				proc.destroyForcibly();
			}
			logger.debug("Linux systemd-inhibit terminated: childPid={}", proc.pid());
		}
	}
}