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

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Copies made by dragging between disk windows and from the desktop, on disks made in code. */
public class FileCopierTest {
	private static ProdosFormatDisk prodos(String volume) {
		return ProdosFormatDisk.create(volume + ".po", volume, new ProdosOrderedBlockDevice(
				DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, volume).get(), BlockDevice.STANDARD_BLOCK_SIZE))[0];
	}

	@Test
	public void filesAndFoldersCopyBetweenDisksAndNamesAreNotOverwritten() throws Exception {
		ProdosFormatDisk source = prodos("SOURCE");
		ProdosFileEntry program = (ProdosFileEntry) source.createFile();
		program.setFilename("PROGRAM");
		program.setFiletype("BIN");
		program.setAuxiliaryType(0x0300);
		program.setFileData(new byte[] { (byte) 0xa9, 0x00, 0x60 });
		program.setLocked(true);
		var folder = source.createDirectory("DOCS");
		FileEntry note = folder.createFile();
		note.setFilename("NOTE");
		note.setFiletype("TXT");
		note.setFileData("HI\r".getBytes());

		ProdosFormatDisk target = prodos("TARGET");
		FileCopier.Result first = FileCopier.copy(target, List.of(program, (FileEntry) folder));
		assertEquals(List.of("PROGRAM", "NOTE"), first.copied());
		ProdosFileEntry copy = (ProdosFileEntry) NameRules.existing(target, "PROGRAM", null).orElseThrow();
		assertEquals("BIN", copy.getFiletype());
		assertEquals(0x0300, copy.getAuxiliaryType());
		assertTrue(copy.isLocked());
		assertArrayEquals(program.getFileData(), copy.getFileData());
		assertTrue(NameRules.existing(target, "DOCS", null).orElseThrow().isDirectory());

		FileCopier.Result again = FileCopier.copy(target, List.of(program));
		assertTrue(again.copied().isEmpty());
		assertEquals(List.of("PROGRAM"), again.skipped());
	}

	@Test
	public void desktopFilesAreImportedWithASuggestedType(@TempDir Path folder) throws Exception {
		Path text = folder.resolve("read me.txt");
		Files.writeString(text, "HELLO\r");
		DosFormatDisk dos = DosFormatDisk.create("d.dsk", new OrderedTrackSectorDevice(
				DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "d").get(), SectorOrder.DOS))[0];
		FileCopier.Result result = FileCopier.importFiles(dos, List.of(text, folder));
		assertEquals(1, result.copied().size());
		assertEquals(1, result.skipped().size());		// the folder
		FileEntry imported = dos.getFiles().getFirst();
		assertEquals("T", imported.getFiletype());
		assertEquals("READ ME.TXT", imported.getFilename().trim());
	}

	@Test
	public void aTypeTheTargetCannotStoreIsReported() throws Exception {
		ProdosFormatDisk source = prodos("ICONDISK");
		ProdosFileEntry icons = (ProdosFileEntry) source.createFile();
		icons.setFilename("ICONS");
		icons.setFiletype(0xca);
		icons.setFileData(new byte[] { 1, 2, 3 });
		DosFormatDisk dos = DosFormatDisk.create("d.dsk", new OrderedTrackSectorDevice(
				DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "d").get(), SectorOrder.DOS))[0];
		FileCopier.Result result = FileCopier.copy(dos, List.of(icons));
		assertEquals(List.of("ICONS"), result.copied());
		assertEquals(1, result.typeChanges().size());
		assertTrue(result.typeChanges().getFirst().startsWith("ICONS: ICN became "), result.typeChanges().getFirst());
		assertTrue(FileCopier.copy(prodos("OTHER"), List.of(icons)).typeChanges().isEmpty());
	}
}
