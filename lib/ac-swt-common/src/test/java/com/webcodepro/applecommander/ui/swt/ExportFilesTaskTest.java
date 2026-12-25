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
package com.webcodepro.applecommander.ui.swt;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.ui.swt.util.BackgroundWork;
import com.webcodepro.applecommander.util.AppleUtil;

/**
 * Display-free tests for the export step loop, exporting from a DOS 3.3
 * disk built in memory into a temporary folder.
 */
public class ExportFilesTaskTest {
	private static final int FILE_COUNT = 5;

	@Test
	public void exportsEveryFileWhenNotCancelled(@TempDir Path folder) throws Exception {
		FormattedDisk disk = newDiskWithFiles();
		List<FileEntry> entries = disk.getFiles();
		List<String> progress = new ArrayList<>();
		TestQuestions questions = new TestQuestions();
		ExportFilesTask task = new ExportFilesTask(entries, null, folder.toString(),
				(index, total, entry) -> progress.add(index + "/" + total + " " + entry.getFilename().trim()),
				questions);

		int exported = task.run(new TestContext(-1));

		assertEquals(FILE_COUNT, exported);
		assertEquals(List.of("0/5 FILE0", "1/5 FILE1", "2/5 FILE2", "3/5 FILE3", "4/5 FILE4"), progress);
		for (FileEntry entry : entries) {
			File file = new File(folder.toFile(), AppleUtil.getNiceFilename(entry.getFilename()));
			assertArrayEquals(disk.getFileData(entry), Files.readAllBytes(file.toPath()));
		}
		assertEquals(List.of(), questions.asked);
	}

	@Test
	public void cancelAfterKFilesWritesExactlyK(@TempDir Path folder) throws Exception {
		FormattedDisk disk = newDiskWithFiles();
		for (int k=0; k<=FILE_COUNT; k++) {
			Path target = Files.createDirectory(folder.resolve("cancel-" + k));
			TestContext context = new TestContext(k);
			ExportFilesTask task = new ExportFilesTask(disk.getFiles(), new TestFilter(null),
					target.toString(), context::cancelAtIndex, new TestQuestions());

			int exported = task.run(context);

			assertEquals(k, exported, "cancel requested before file index " + k);
			assertEquals(k, fileCount(target), "files written after cancel at " + k);
		}
	}

	@Test
	public void errorIsReportedAndExportGoesOnWhenAsked(@TempDir Path folder) throws Exception {
		FormattedDisk disk = newDiskWithFiles();
		TestQuestions questions = new TestQuestions();
		questions.continueAfterError = true;
		ExportFilesTask task = new ExportFilesTask(disk.getFiles(), new TestFilter("FILE2"),
				folder.toString(), (index, total, entry) -> {}, questions);

		int exported = task.run(new TestContext(-1));

		assertEquals(FILE_COUNT - 1, exported);
		assertEquals(FILE_COUNT - 1, fileCount(folder));
		assertEquals(List.of("error " + folder.resolve("FILE2.bin") + ": cannot read FILE2"), questions.asked);
	}

	@Test
	public void errorStopsTheExportWhenTheUserCancels(@TempDir Path folder) throws Exception {
		FormattedDisk disk = newDiskWithFiles();
		TestQuestions questions = new TestQuestions();
		questions.continueAfterError = false;
		ExportFilesTask task = new ExportFilesTask(disk.getFiles(), new TestFilter("FILE2"),
				folder.toString(), (index, total, entry) -> {}, questions);

		int exported = task.run(new TestContext(-1));

		assertEquals(2, exported);
		assertEquals(2, fileCount(folder));
		assertEquals(1, questions.asked.size());
	}

	@Test
	public void existingFileIsKeptUnlessTheUserAgreesToReplaceIt(@TempDir Path folder) throws Exception {
		FormattedDisk disk = newDiskWithFiles();
		Path existing = folder.resolve("FILE1.bin");
		Files.write(existing, new byte[] { 'K', 'E', 'E', 'P' });
		TestQuestions questions = new TestQuestions();
		questions.overwrite = false;
		ExportFilesTask task = new ExportFilesTask(disk.getFiles(), new TestFilter(null),
				folder.toString(), (index, total, entry) -> {}, questions);

		assertEquals(FILE_COUNT - 1, task.run(new TestContext(-1)));
		assertArrayEquals(new byte[] { 'K', 'E', 'E', 'P' }, Files.readAllBytes(existing));
		assertEquals(List.of("overwrite " + existing), questions.asked);

		questions.overwrite = true;
		assertEquals(FILE_COUNT, task.run(new TestContext(-1)));
		assertArrayEquals(disk.getFileData(disk.getFiles().get(1)), Files.readAllBytes(existing));
	}

	@Test
	public void withoutAFolderEachFileIsAskedForAndMayBeSkipped(@TempDir Path folder) throws Exception {
		FormattedDisk disk = newDiskWithFiles();
		TestQuestions questions = new TestQuestions();
		// Save the even-numbered files; skip the odd ones (the save dialog was closed).
		questions.chooser = entry -> {
			String name = entry.getFilename().trim();
			return (name.charAt(name.length()-1) - '0') % 2 == 0
					? folder.resolve(name + ".out").toString() : null;
		};
		ExportFilesTask task = new ExportFilesTask(disk.getFiles(), null, null,
				(index, total, entry) -> {}, questions);

		int exported = task.run(new TestContext(-1));

		assertEquals(3, exported);
		assertEquals(3, fileCount(folder));
		assertTrue(Files.exists(folder.resolve("FILE4.out")));
		assertEquals(List.of("choose FILE0", "choose FILE1", "choose FILE2", "choose FILE3", "choose FILE4"),
				questions.asked);
	}

	private static FormattedDisk newDiskWithFiles() throws Exception {
		Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new-disk").get();
		FormattedDisk disk = DosFormatDisk.create("export-test.dsk",
				new OrderedTrackSectorDevice(source, SectorOrder.DOS))[0];
		for (int i=0; i<FILE_COUNT; i++) {
			FileEntry entry = disk.createFile();
			entry.setFilename("FILE" + i);
			entry.setFiletype("B");
			entry.setAddress(0x2000);
			entry.setFileData(new byte[] { (byte) i, 1, 2, 3 });
		}
		return disk;
	}

	private static long fileCount(Path folder) throws Exception {
		try (var files = Files.list(folder)) {
			return files.count();
		}
	}

	/** Exports the raw data as NAME.bin, and fails for one chosen file. */
	private static class TestFilter implements FileFilter {
		private final String failingName;
		TestFilter(String failingName) {
			this.failingName = failingName;
		}
		@Override
		public byte[] filter(FileEntry fileEntry) {
			String name = fileEntry.getFilename().trim();
			if (name.equals(failingName)) {
				throw new IllegalStateException("cannot read " + name);
			}
			return fileEntry.getFormattedDisk().getFileData(fileEntry);
		}
		@Override
		public String getSuggestedFileName(FileEntry fileEntry) {
			return fileEntry.getFilename().trim() + ".bin";
		}
	}

	/** Records every question and gives preset answers. */
	private static class TestQuestions implements ExportFilesTask.Questions {
		final List<String> asked = new ArrayList<>();
		java.util.function.Function<FileEntry,String> chooser = entry -> null;
		boolean overwrite;
		boolean continueAfterError;
		@Override
		public String chooseFilename(FileEntry entry) {
			asked.add("choose " + entry.getFilename().trim());
			return chooser.apply(entry);
		}
		@Override
		public boolean overwrite(String filename) {
			asked.add("overwrite " + filename);
			return overwrite;
		}
		@Override
		public boolean continueAfterError(String filename, String errorMessage) {
			asked.add("error " + filename + ": " + errorMessage);
			return continueAfterError;
		}
	}

	/**
	 * Runs user-interface callbacks inline and requests cancel when the
	 * progress callback announces a chosen file index.
	 */
	private static class TestContext implements BackgroundWork.Context {
		private final int cancelIndex;
		private final AtomicBoolean cancelled = new AtomicBoolean();

		TestContext(int cancelIndex) {
			this.cancelIndex = cancelIndex;
		}
		void cancelAtIndex(int index, int total, FileEntry entry) {
			if (index == cancelIndex) {
				cancelled.set(true);
			}
		}
		@Override
		public boolean isCancelled() {
			return cancelled.get();
		}
		@Override
		public void onUiThread(Runnable runnable) {
			runnable.run();
		}
		@Override
		public <R> R callOnUiThread(Supplier<R> supplier) {
			return supplier.get();
		}
	}
}
