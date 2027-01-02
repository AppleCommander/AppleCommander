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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.hint.Hint;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;

public class DiskImageLoaderTest {
	/** Write a blank, freshly formatted 140K ProDOS disk image. */
	static Path writeProdosImage(Path path, String volumeName) throws IOException {
		Source source = DataBufferSource.create(140 * 1024, path.getFileName().toString())
				.hints(Hint.PRODOS_BLOCK_ORDER).get();
		BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
		ProdosFormatDisk.create(path.getFileName().toString(), volumeName, device);
		return Files.write(path, source.readAllBytes().asBytes());
	}

	@Test
	public void recognizedImageLoads(@TempDir Path dir) throws IOException {
		Path image = writeProdosImage(dir.resolve("blank.po"), "DROPPED");
		DiskImageLoader.Result result = DiskImageLoader.load(List.of(image.toString()));
		assertFalse(result.hasProblems(), () -> "unexpected: " + result);
		assertEquals(1, result.loaded().size());
		assertEquals(image.toString(), result.loaded().getFirst().path());
		assertEquals("DROPPED", result.loaded().getFirst().disks()[0].getDiskName().replace("/", ""));
	}

	@Test
	public void mixedDropSortsEachFile(@TempDir Path dir) throws IOException {
		Path first = writeProdosImage(dir.resolve("first.po"), "FIRST");
		Path text = Files.writeString(dir.resolve("notes.txt"), "Not a disk image.\n");
		Path second = writeProdosImage(dir.resolve("second.po"), "SECOND");
		Path missing = dir.resolve("missing.dsk");
		DiskImageLoader.Result result = DiskImageLoader.load(List.of(
				first.toString(), text.toString(), missing.toString(), second.toString()));
		assertTrue(result.hasProblems());
		assertEquals(List.of(first.toString(), second.toString()),
				result.loaded().stream().map(DiskImageLoader.Loaded::path).toList());
		assertEquals(List.of(text.toString()), result.unrecognized());
		assertEquals(List.of(missing.toString()),
				result.unreadable().stream().map(DiskImageLoader.Unreadable::path).toList());
	}

	@Test
	public void folderDoesNotOpen(@TempDir Path dir) throws IOException {
		Path folder = Files.createDirectory(dir.resolve("folder.dsk"));
		DiskImageLoader.Result result = DiskImageLoader.load(List.of(folder.toString()));
		assertTrue(result.loaded().isEmpty());
		assertTrue(result.hasProblems());
	}

	@Test
	public void nothingGivenIsNothingLoaded() {
		DiskImageLoader.Result result = DiskImageLoader.load(List.of());
		assertTrue(result.loaded().isEmpty());
		assertFalse(result.hasProblems());
	}
}
