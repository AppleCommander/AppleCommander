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
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.ui.ImportSpecification;
import com.webcodepro.applecommander.ui.swt.util.BackgroundWork;

/**
 * Display-free tests for the import step loop, against a blank DOS 3.3
 * disk built in memory.
 */
public class ImportFilesTaskTest {
	private static final int FILE_COUNT = 5;

	@Test
	public void importsEveryFileWhenNotCancelled() throws Exception {
		FormattedDisk disk = newDosDisk();
		List<String> progress = new ArrayList<>();
		ImportFilesTask task = new ImportFilesTask(specs(FILE_COUNT), disk, disk,
				(index, total, spec) -> progress.add(index + "/" + total + " " + spec.getTargetFilename()),
				() -> Boolean.FALSE);

		int imported = task.run(new TestContext(-1));

		assertEquals(FILE_COUNT, imported);
		assertEquals(List.of("0/5 FILE0", "1/5 FILE1", "2/5 FILE2", "3/5 FILE3", "4/5 FILE4"), progress);
		assertEquals(List.of("FILE0", "FILE1", "FILE2", "FILE3", "FILE4"), filenames(disk));
	}

	@Test
	public void cancelAfterKFilesImportsExactlyK() throws Exception {
		for (int k=0; k<=FILE_COUNT; k++) {
			FormattedDisk disk = newDosDisk();
			TestContext context = new TestContext(k);
			ImportFilesTask task = new ImportFilesTask(specs(FILE_COUNT), disk, disk,
					context::cancelAtIndex, () -> Boolean.FALSE);

			int imported = task.run(context);

			assertEquals(k, imported, "cancel requested before file index " + k);
			assertEquals(k, filenames(disk).size(), "files on disk after cancel at " + k);
		}
	}

	@Test
	public void readsSourceFileWhenSpecificationHasNoData(@TempDir Path tempDir) throws Exception {
		byte[] content = "HELLO FROM A FILE".getBytes();
		Path source = tempDir.resolve("hello.txt");
		Files.write(source, content);
		FormattedDisk disk = newDosDisk();
		ImportSpecification spec = new ImportSpecification(source.toString(), "HELLO", "T");
		ImportFilesTask task = new ImportFilesTask(List.of(spec), disk, disk,
				(index, total, s) -> {}, () -> Boolean.FALSE);

		int imported = task.run(new TestContext(-1));

		assertEquals(1, imported);
		FileEntry entry = disk.getFiles().get(0);
		assertEquals("HELLO", entry.getFilename().trim());
		byte[] stored = entry.getFileData();
		// DOS 3.3 stores text with the high bit set.
		byte[] prefix = new byte[content.length];
		for (int i=0; i<content.length; i++) {
			prefix[i] = (byte) (stored[i] & 0x7f);
		}
		assertArrayEquals(content, prefix);
	}

	private static FormattedDisk newDosDisk() {
		Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new-disk").get();
		return DosFormatDisk.create("import-test.dsk",
				new OrderedTrackSectorDevice(source, SectorOrder.DOS))[0];
	}

	private static List<ImportSpecification> specs(int count) {
		List<ImportSpecification> specs = new ArrayList<>();
		for (int i=0; i<count; i++) {
			ImportSpecification spec = new ImportSpecification("file" + i + ".bin", "FILE" + i, "B");
			spec.setAddress(0x2000);
			spec.setFileData(new byte[] { (byte) i, 1, 2, 3 });
			specs.add(spec);
		}
		return specs;
	}

	private static List<String> filenames(FormattedDisk disk) throws Exception {
		List<String> names = new ArrayList<>();
		for (FileEntry entry : disk.getFiles()) {
			if (!entry.isDeleted()) {
				names.add(entry.getFilename().trim());
			}
		}
		return names;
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
		void cancelAtIndex(int index, int total, ImportSpecification spec) {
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
