package com.stayawake.state;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.SwingUtilities;
import javax.swing.Timer;

import io.reactivex.rxjava3.annotations.NonNull;
import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.plugins.RxJavaPlugins;

public final class SwingEdtScheduler extends Scheduler {
	private static final SwingEdtScheduler INSTANCE = new SwingEdtScheduler();

	private SwingEdtScheduler() {
	}

	public static SwingEdtScheduler instance() {
		return INSTANCE;
	}

	@Override
	public @NonNull Worker createWorker() {
		return new SwingEdtWorker();
	}

	private static final class SwingEdtWorker extends Worker {
		private final CompositeDisposable tasks = new CompositeDisposable();
		private final AtomicBoolean disposed = new AtomicBoolean(false);

		@Override
		public @NonNull Disposable schedule(@NonNull Runnable rawRun, long delay, @NonNull TimeUnit unit) {
			if (disposed.get()) {
				return Disposable.disposed();
			}

			Runnable decorated = RxJavaPlugins.onSchedule(rawRun);
			long delayMillis = Math.max(0L, unit.toMillis(delay));

			if (delayMillis == 0L) {
				ImmediateEdtDisposable task = new ImmediateEdtDisposable(decorated, tasks);
				if (!tasks.add(task)) {
					return Disposable.disposed();
				}
				SwingUtilities.invokeLater(task);
				return task;
			}

			int clampedDelay = (int) Math.min(delayMillis, Integer.MAX_VALUE);
			DelayedEdtDisposable task = new DelayedEdtDisposable(decorated, clampedDelay, tasks);
			if (!tasks.add(task)) {
				return Disposable.disposed();
			}
			task.start();
			return task;
		}

		@Override
		public void dispose() {
			if (disposed.compareAndSet(false, true)) {
				tasks.dispose();
			}
		}

		@Override
		public boolean isDisposed() {
			return disposed.get();
		}
	}

	private static final class ImmediateEdtDisposable implements Disposable, Runnable {
		private final Runnable delegate;
		private final CompositeDisposable parent;
		private final AtomicBoolean done = new AtomicBoolean(false);

		ImmediateEdtDisposable(Runnable delegate, CompositeDisposable parent) {
			this.delegate = delegate;
			this.parent = parent;
		}

		@Override
		public void run() {
			if (done.compareAndSet(false, true)) {
				try {
					delegate.run();
				} catch (Throwable t) {
					RxJavaPlugins.onError(t);
				} finally {
					parent.delete(this);
				}
			}
		}

		@Override
		public void dispose() {
			if (done.compareAndSet(false, true)) {
				parent.delete(this);
			}
		}

		@Override
		public boolean isDisposed() {
			return done.get();
		}
	}

	private static final class DelayedEdtDisposable implements Disposable {
		private final CompositeDisposable parent;
		private final AtomicBoolean done = new AtomicBoolean(false);
		private final Timer timer;

		DelayedEdtDisposable(Runnable delegate, int delayMillis, CompositeDisposable parent) {
			this.parent = parent;
			this.timer = new Timer(delayMillis, e -> {
				if (done.compareAndSet(false, true)) {
					try {
						delegate.run();
					} catch (Throwable t) {
						RxJavaPlugins.onError(t);
					} finally {
						parent.delete(this);
					}
				}
			});
			this.timer.setRepeats(false);
		}

		void start() {
			Runnable starter = () -> {
				if (!done.get()) {
					timer.start();
					if (done.get()) {
						timer.stop();
					}
				}
			};
			if (SwingUtilities.isEventDispatchThread()) {
				starter.run();
			} else {
				SwingUtilities.invokeLater(starter);
			}
		}

		@Override
		public void dispose() {
			if (done.compareAndSet(false, true)) {
				if (SwingUtilities.isEventDispatchThread()) {
					timer.stop();
				} else {
					SwingUtilities.invokeLater(timer::stop);
				}
				parent.delete(this);
			}
		}

		@Override
		public boolean isDisposed() {
			return done.get();
		}
	}
}