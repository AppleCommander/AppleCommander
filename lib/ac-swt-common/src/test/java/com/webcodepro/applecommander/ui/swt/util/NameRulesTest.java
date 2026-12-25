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

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.SectorOrder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Names typed in the SWT rename and create-directory dialogs. */
public class NameRulesTest {
	private static BlockDevice device(String name) {
		return new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, name).get(),
				BlockDevice.STANDARD_BLOCK_SIZE);
	}

	@Test
	public void prodosVolumeRenameAndDirectories() throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("p.po", "OLD", device("p"))[0];
		assertTrue(NameRules.canRenameVolume(disk));
		String name = NameRules.volumeName(disk, "  my disk 2 ").orElseThrow();
		assertEquals("MY.DISK.2", name.toUpperCase());
		disk.setDiskName(name);
		assertEquals("/MY.DISK.2/", disk.getDiskName().toUpperCase());
		assertTrue(NameRules.volumeName(disk, "   ").isEmpty());

		DirectoryEntry docs = disk.createDirectory(NameRules.fileName(disk, "docs").orElseThrow());
		FileEntry docsEntry = (FileEntry) docs;
		assertTrue(NameRules.existing(disk, "DOCS", null).isPresent());
		assertTrue(NameRules.existing(disk, "docs", docsEntry).isEmpty());	// itself, when renaming
		assertEquals("", NameRules.existing(disk, "OTHER", null).map(FileEntry::getFilename).orElse(""));
		docsEntry.setFilename("LETTERS");
		assertEquals("LETTERS", disk.getFiles().getFirst().getFilename().trim().toUpperCase());
	}

	@Test
	public void pascalVolumeNamesStopAtSeven() {
		PascalFormatDisk disk = PascalFormatDisk.create("p.po", "OLD", device("q"))[0];
		assertTrue(NameRules.canRenameVolume(disk));
		String name = NameRules.volumeName(disk, "longvolumename").orElseThrow();
		assertEquals("LONGVOL", name);
		disk.setDiskName(name);
		assertTrue(disk.getDiskName().contains("LONGVOL"));
	}

	@Test
	public void dosVolumeIsANumber() {
		DosFormatDisk disk = DosFormatDisk.create("d.dsk", new OrderedTrackSectorDevice(
				DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "d").get(), SectorOrder.DOS))[0];
		assertTrue(NameRules.canRenameVolume(disk));
		disk.setDiskName(NameRules.volumeName(disk, " 42 ").orElseThrow());
		assertEquals(42, disk.getVolumeNumber());
		assertTrue(NameRules.volumeName(disk, " ").isEmpty());
		assertThrows(IllegalArgumentException.class, () -> disk.setDiskName("VOLUME"));
	}
}
