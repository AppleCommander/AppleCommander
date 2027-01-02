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
package com.webcodepro.applecommander.storage;

import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Reordering a catalog the way dragging rows does, on disks made in code. */
public class DirectoryOrderTest {
	private static final List<String> ABCDE = List.of("A", "B", "C", "D", "E");

	@Test
	public void movedAndStep() {
		assertEquals(List.of("C", "A", "B", "D", "E"), DirectoryOrder.moved(ABCDE, List.of("C"), 0));
		assertEquals(List.of("A", "C", "D", "B", "E"), DirectoryOrder.moved(ABCDE, List.of("B"), 4));
		assertEquals(List.of("A", "C", "E", "B", "D"), DirectoryOrder.moved(ABCDE, List.of("D", "B"), 5));
		assertEquals(List.of("B", "D", "A", "C", "E"), DirectoryOrder.moved(ABCDE, List.of("b", "d"), 0));
		assertEquals(ABCDE, DirectoryOrder.moved(ABCDE, List.of("C"), 2));
		assertEquals(ABCDE, DirectoryOrder.moved(ABCDE, List.of("C"), 3));
		assertEquals(List.of("A", "C", "B", "D", "E"), DirectoryOrder.step(ABCDE, List.of("C"), -1));
		assertEquals(List.of("A", "B", "D", "C", "E"), DirectoryOrder.step(ABCDE, List.of("C"), 1));
		assertEquals(ABCDE, DirectoryOrder.step(ABCDE, List.of("A"), -1));
		assertEquals(ABCDE, DirectoryOrder.step(ABCDE, List.of("E"), 1));
	}

	@Test
	public void prodosDirectoryIsReordered() throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("o.po", "ORDER", new ProdosOrderedBlockDevice(
				DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "o").get(), BlockDevice.STANDARD_BLOCK_SIZE))[0];
		for (String name : List.of("FIRST", "SECOND", "THIRD")) add(disk, name);
		assertTrue(DirectoryOrder.canReorder(disk));
		List<String> order = DirectoryOrder.moved(DirectoryOrder.names(disk), List.of("THIRD"), 0);
		DirectoryOrder.apply(disk, order);
		assertEquals(List.of("THIRD", "FIRST", "SECOND"), DirectoryOrder.names(disk));
		assertArrayEquals("THIRD\r".getBytes(), disk.getFiles().getFirst().getFileData());
	}

	@Test
	public void dosCatalogIsReorderedAndDeletedEntriesKept() throws Exception {
		DosFormatDisk disk = DosFormatDisk.create("o.dsk", new OrderedTrackSectorDevice(
				DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "o").get(), SectorOrder.DOS))[0];
		for (String name : List.of("HELLO", "GONE", "MENU", "GAME")) add(disk, name);
		disk.getFiles().get(1).delete();
		assertTrue(DirectoryOrder.canReorder(disk));
		assertEquals(List.of("HELLO", "MENU", "GAME"), DirectoryOrder.names(disk));
		DirectoryOrder.apply(disk, DirectoryOrder.step(DirectoryOrder.names(disk), List.of("GAME"), -1));
		assertEquals(List.of("HELLO", "GAME", "MENU"), DirectoryOrder.names(disk));
		List<FileEntry> files = disk.getFiles();
		assertEquals(4, files.size());
		assertTrue(files.get(3).isDeleted());
		StringBuilder text = new StringBuilder();	// DOS text reads as whole sectors, high bit set
		for (int i = 0; i < 5; i++) text.append((char) (files.get(1).getFileData()[i] & 0x7f));
		assertEquals("GAME\r", text.toString());
		assertThrows(IllegalArgumentException.class, () -> disk.reorderCatalog(List.of("NOPE")));
	}

	private static void add(FormattedDisk disk, String name) throws Exception {
		FileEntry entry = disk.createFile();
		entry.setFilename(name);
		entry.setFiletype(disk instanceof DosFormatDisk ? "T" : "TXT");
		entry.setFileData((name + "\r").getBytes());
	}
}
