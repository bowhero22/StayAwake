package com.stayawake.platform;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SingleInstanceLock implements AutoCloseable {
	private static final Logger logger = LoggerFactory.getLogger(SingleInstanceLock.class);
	private static final String LOCK_FILE_NAME = "app.lock";

	private final Path lockDir;
	private final Path lockFile;

	private FileChannel channel;
	private FileLock lock;

	public SingleInstanceLock(Path lockDir) {
		this.lockDir = lockDir;
		this.lockFile = lockDir.resolve(LOCK_FILE_NAME);
	}

	/**
	 * Attempts to acquire an exclusive OS-level lock for this application instance.
	 *
	 * @return {@code true} if the lock was acquired, {@code false} if another
	 *         instance holds it.
	 */
	public synchronized boolean tryAcquire() {
		if (lock != null && lock.isValid()) {
			return true;
		}

		FileChannel openedChannel = null;
		try {
			Files.createDirectories(lockDir);
			// Do NOT use TRUNCATE_EXISTING here: it would interfere with an already-running
			// instance.
			openedChannel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
			FileLock acquiredLock = openedChannel.tryLock();
			if (acquiredLock == null) {
				closeQuietly(openedChannel);
				return false;
			}

			this.channel = openedChannel;
			this.lock = acquiredLock;
			writeCurrentPid(openedChannel);
			logger.info("Single-instance lock acquired: path={}, pid={}", lockFile, ProcessHandle.current().pid());
			return true;
		} catch (OverlappingFileLockException e) {
			closeQuietly(openedChannel);
			return false;
		} catch (IOException e) {
			closeQuietly(openedChannel);
			// Fail-open if the filesystem does not support locking or is inaccessible
			logger.warn("Failed to initialize single-instance lock (continuing without lock): path={}", lockFile, e);
			return true;
		}
	}

	public synchronized void release() {
		if (lock != null) {
			try {
				if (lock.isValid()) {
					lock.release();
				}
			} catch (IOException e) {
				logger.debug("Failed to release file lock: path={}", lockFile, e);
			} finally {
				lock = null;
			}
		}

		if (channel != null) {
			closeQuietly(channel);
			channel = null;
			logger.info("Single-instance lock released: path={}", lockFile);
		}
		// Intentionally do NOT delete app.lock to avoid POSIX unlink/recreate race
		// conditions.
	}

	@Override
	public void close() {
		release();
	}

	public Path getLockFile() {
		return lockFile;
	}

	private void writeCurrentPid(FileChannel targetChannel) {
		try {
			targetChannel.truncate(0);
			byte[] payload = (ProcessHandle.current().pid() + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
			targetChannel.write(ByteBuffer.wrap(payload));
			targetChannel.force(true);
		} catch (IOException e) {
			logger.debug("Failed to write PID to lock file: path={}", lockFile, e);
		}
	}

	private void closeQuietly(FileChannel targetChannel) {
		if (targetChannel == null) {
			return;
		}
		try {
			targetChannel.close();
		} catch (IOException ignored) {
		}
	}
}