/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2026 by Robert Greene and others
 * robgreene at users.sourceforge.net
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the
 * Free Software Foundation; either version 2 of the License, or (at your
 * option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package com.webcodepro.applecommander.ui.swt.util;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.eclipse.swt.SWTException;
import org.eclipse.swt.widgets.Display;

/**
 * Runs long or blocking work on a background thread and reports back to the
 * user-interface thread.
 * <p>
 * The task itself must never touch a widget. It reaches the user-interface
 * thread through its {@link Context}, checks {@link Context#isCancelled()}
 * between steps, and returns a result. The completion and error callbacks
 * always run on the user-interface thread.
 */
public final class BackgroundWork<T> {
	/** The thread name prefix for background work. */
	public static final String THREAD_NAME_PREFIX = "applecommander-worker-"; //$NON-NLS-1$

	private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(new WorkerThreadFactory());

	/** How background work reaches the user-interface thread. */
	public interface UiThread {
		/** Run on the user-interface thread later, without waiting. */
		void asyncExec(Runnable runnable);
		/** Run on the user-interface thread and wait for it to finish. */
		void syncExec(Runnable runnable);
	}

	/** What a task sees while it runs on the background thread. */
	public interface Context {
		/** True once cancel was requested; the task should stop at the next step. */
		boolean isCancelled();
		/** Run on the user-interface thread later, without waiting (progress updates). */
		void onUiThread(Runnable runnable);
		/**
		 * Run on the user-interface thread, wait, and return its value (questions
		 * to the user). Returns null when the user interface is gone.
		 */
		<R> R callOnUiThread(Supplier<R> supplier);
	}

	/** The work to run on the background thread. */
	@FunctionalInterface
	public interface Task<T> {
		T run(Context context) throws Exception;
	}

	/** Called on the user-interface thread when the task returns. */
	@FunctionalInterface
	public interface Completion<T> {
		void done(T result, boolean cancelled);
	}

	private final AtomicBoolean cancelled = new AtomicBoolean();
	private final UiThread uiThread;

	private BackgroundWork(UiThread uiThread) {
		this.uiThread = uiThread;
	}

	/**
	 * Start a task on a background thread. {@code onDone} receives the result
	 * and whether cancel was requested; {@code onError} receives anything the
	 * task threw. Both run on the user-interface thread.
	 */
	public static <T> BackgroundWork<T> start(UiThread uiThread, Task<T> task,
			Completion<T> onDone, Consumer<Throwable> onError) {
		BackgroundWork<T> work = new BackgroundWork<>(uiThread);
		EXECUTOR.execute(() -> work.run(task, onDone, onError));
		return work;
	}

	/** Access the user-interface thread of an SWT display. */
	public static UiThread uiThread(Display display) {
		return new UiThread() {
			@Override
			public void asyncExec(Runnable runnable) {
				try {
					display.asyncExec(runnable);
				} catch (SWTException ex) {
					// The display is gone (the application is closing); nothing to report to.
				}
			}
			@Override
			public void syncExec(Runnable runnable) {
				try {
					display.syncExec(runnable);
				} catch (SWTException ex) {
					// The display is gone (the application is closing); nothing to report to.
				}
			}
		};
	}

	/** Ask the task to stop at its next step. */
	public void cancel() {
		cancelled.set(true);
	}

	/** True once cancel was requested. */
	public boolean isCancelled() {
		return cancelled.get();
	}

	private void run(Task<T> task, Completion<T> onDone, Consumer<Throwable> onError) {
		Context context = new Context() {
			@Override
			public boolean isCancelled() {
				return cancelled.get();
			}
			@Override
			public void onUiThread(Runnable runnable) {
				uiThread.asyncExec(runnable);
			}
			@Override
			public <R> R callOnUiThread(Supplier<R> supplier) {
				Object[] answer = new Object[1];
				uiThread.syncExec(() -> answer[0] = supplier.get());
				@SuppressWarnings("unchecked")
				R result = (R) answer[0];
				return result;
			}
		};
		try {
			T result = task.run(context);
			uiThread.asyncExec(() -> onDone.done(result, cancelled.get()));
		} catch (Throwable t) {
			uiThread.asyncExec(() -> onError.accept(t));
		}
	}

	/** Named daemon threads, so background work never keeps the application alive. */
	private static class WorkerThreadFactory implements ThreadFactory {
		private final AtomicInteger count = new AtomicInteger();
		@Override
		public Thread newThread(Runnable runnable) {
			Thread thread = new Thread(runnable, THREAD_NAME_PREFIX + count.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		}
	}
}
