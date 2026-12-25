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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Display-free tests for {@link BackgroundWork}. A single-thread executor
 * stands in for the SWT user-interface thread.
 */
public class BackgroundWorkTest {
	private static final String UI_THREAD_NAME = "test-ui-thread";

	private final ExecutorService ui = Executors.newSingleThreadExecutor(r -> new Thread(r, UI_THREAD_NAME));
	private final BackgroundWork.UiThread uiThread = new BackgroundWork.UiThread() {
		@Override
		public void asyncExec(Runnable runnable) {
			ui.execute(runnable);
		}
		@Override
		public void syncExec(Runnable runnable) {
			try {
				ui.submit(runnable).get();
			} catch (Exception ex) {
				throw new RuntimeException(ex);
			}
		}
	};

	@AfterEach
	public void tearDown() {
		ui.shutdownNow();
	}

	@Test
	public void runsTaskOnNamedDaemonWorkerAndCompletesOnUiThread() throws Exception {
		AtomicReference<Thread> worker = new AtomicReference<>();
		AtomicReference<String> doneThread = new AtomicReference<>();
		AtomicReference<String> result = new AtomicReference<>();
		AtomicReference<Boolean> cancelledFlag = new AtomicReference<>();
		CountDownLatch done = new CountDownLatch(1);
		BackgroundWork<String> work = BackgroundWork.start(uiThread, context -> {
			worker.set(Thread.currentThread());
			return "ok";
		}, (value, cancelled) -> {
			doneThread.set(Thread.currentThread().getName());
			result.set(value);
			cancelledFlag.set(cancelled);
			done.countDown();
		}, error -> done.countDown());

		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertEquals("ok", result.get());
		assertEquals(Boolean.FALSE, cancelledFlag.get());
		assertTrue(worker.get().getName().startsWith(BackgroundWork.THREAD_NAME_PREFIX));
		assertTrue(worker.get().isDaemon());
		assertEquals(UI_THREAD_NAME, doneThread.get());
		assertFalse(work.isCancelled());
	}

	@Test
	public void progressRunsOnUiThreadInOrder() throws Exception {
		List<String> progress = new CopyOnWriteArrayList<>();
		CountDownLatch done = new CountDownLatch(1);
		BackgroundWork.start(uiThread, context -> {
			for (int i=0; i<5; i++) {
				final int step = i;
				context.onUiThread(() -> progress.add(Thread.currentThread().getName() + ":" + step));
			}
			return null;
		}, (value, cancelled) -> done.countDown(), error -> done.countDown());

		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertEquals(List.of(UI_THREAD_NAME + ":0", UI_THREAD_NAME + ":1", UI_THREAD_NAME + ":2",
				UI_THREAD_NAME + ":3", UI_THREAD_NAME + ":4"), progress);
	}

	@Test
	public void callOnUiThreadReturnsTheAnswerToTheWorker() throws Exception {
		AtomicReference<Boolean> answer = new AtomicReference<>();
		AtomicReference<String> askedOn = new AtomicReference<>();
		CountDownLatch done = new CountDownLatch(1);
		BackgroundWork.start(uiThread, context -> {
			answer.set(context.callOnUiThread(() -> {
				askedOn.set(Thread.currentThread().getName());
				return Boolean.TRUE;
			}));
			return null;
		}, (value, cancelled) -> done.countDown(), error -> done.countDown());

		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertEquals(Boolean.TRUE, answer.get());
		assertEquals(UI_THREAD_NAME, askedOn.get());
	}

	@Test
	public void callOnUiThreadReturnsNullWhenTheUserInterfaceIsGone() throws Exception {
		BackgroundWork.UiThread gone = new BackgroundWork.UiThread() {
			@Override
			public void asyncExec(Runnable runnable) {
				ui.execute(runnable);
			}
			@Override
			public void syncExec(Runnable runnable) {
				// The display was disposed; the runnable never runs.
			}
		};
		AtomicReference<Object> answer = new AtomicReference<>("unset");
		CountDownLatch done = new CountDownLatch(1);
		BackgroundWork.start(gone, context -> {
			answer.set(context.callOnUiThread(() -> Boolean.TRUE));
			return null;
		}, (value, cancelled) -> done.countDown(), error -> done.countDown());

		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertNull(answer.get());
	}

	@Test
	public void cancelIsSeenByTheTaskAndReportedToCompletion() throws Exception {
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch cancelRequested = new CountDownLatch(1);
		AtomicReference<Boolean> cancelledFlag = new AtomicReference<>();
		AtomicReference<Integer> steps = new AtomicReference<>();
		CountDownLatch done = new CountDownLatch(1);
		BackgroundWork<Integer> work = BackgroundWork.start(uiThread, context -> {
			int count = 0;
			while (!context.isCancelled()) {
				count++;
				started.countDown();
				cancelRequested.await(10, TimeUnit.SECONDS);
			}
			return count;
		}, (value, cancelled) -> {
			steps.set(value);
			cancelledFlag.set(cancelled);
			done.countDown();
		}, error -> done.countDown());

		assertTrue(started.await(10, TimeUnit.SECONDS));
		work.cancel();
		cancelRequested.countDown();
		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertTrue(work.isCancelled());
		assertEquals(Boolean.TRUE, cancelledFlag.get());
		assertEquals(1, steps.get());
	}

	@Test
	public void errorsAreReportedOnUiThreadAndCompletionIsSkipped() throws Exception {
		IOException failure = new IOException("disk read failed");
		AtomicReference<Throwable> reported = new AtomicReference<>();
		AtomicReference<String> reportedOn = new AtomicReference<>();
		AtomicReference<Boolean> completed = new AtomicReference<>(false);
		CountDownLatch done = new CountDownLatch(1);
		BackgroundWork.start(uiThread, context -> {
			throw failure;
		}, (value, cancelled) -> {
			completed.set(true);
			done.countDown();
		}, error -> {
			reported.set(error);
			reportedOn.set(Thread.currentThread().getName());
			done.countDown();
		});

		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertSame(failure, reported.get());
		assertEquals(UI_THREAD_NAME, reportedOn.get());
		assertFalse(completed.get());
	}
}
