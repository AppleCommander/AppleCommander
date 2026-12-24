/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2002-2022 by Robert Greene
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

import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.FileStoreFactory;
import org.applecommander.filestore.FileStores;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.applecommander.source.Sources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A 2IMG header can say its 800K image is in DOS sector order (image format 0), as the
 * APDA library's 3.5" disks do. Those images were not recognized at all, because the 800K
 * path always read them in ProDOS block order.
 */
public class UniversalDiskImageDosOrder800kTest {
	/** The DOS sector holding each half of ProDOS blocks 0-7 on a track. */
	private static final int[] BLOCK_HALF_TO_DOS_SECTOR = { 0, 14, 13, 12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 15 };

	@TempDir
	Path tempDir;

	private static byte[] prodosOrderToDosOrder(byte[] prodos) {
		byte[] dos = new byte[prodos.length];
		for (int track = 0; track < prodos.length / 4096; track++) {
			for (int half = 0; half < 16; half++) {
				System.arraycopy(prodos, track * 4096 + half * 256,
						dos, track * 4096 + BLOCK_HALF_TO_DOS_SECTOR[half] * 256, 256);
			}
		}
		return dos;
	}

	private Path universalImage(byte[] data, int imageFormat) throws Exception {
		ByteBuffer header = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
		header.put("2IMGTEST".getBytes(StandardCharsets.US_ASCII));
		header.putShort((short) 64).putShort((short) 1).putInt(imageFormat).putInt(0)
				.putInt(data.length / 512).putInt(64).putInt(data.length);
		Path path = tempDir.resolve("disk.2mg");
		Files.write(path, ByteBuffer.allocate(64 + data.length).put(header.array()).put(data).array());
		return path;
	}

	private static byte[] prodosDisk() throws Exception {
		Source source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "new-disk").get();
		ProdosFormatDisk disk = ProdosFormatDisk.create("disk.po", "DOSORDER",
				new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("HELLO");
		entry.setFiletype("TXT");
		entry.setFileData("HELLO FROM A DOS-ORDER 800K IMAGE".getBytes(StandardCharsets.US_ASCII));
		return source.readAllBytes().asBytes();
	}

	@Test
	public void prodosVolumeInDosOrderIsRead() throws Exception {
		Path path = universalImage(prodosOrderToDosOrder(prodosDisk()), 0);
		DiskFactory.Context ctx = Disks.inspect(Sources.create(path).orElseThrow());
		assertEquals(1, ctx.disks.size());
		FormattedDisk disk = ctx.disks.get(0);
		assertEquals("DOSORDER", disk.getDiskName().replace("/", ""));
		FileEntry file = disk.getFiles().get(0);
		assertEquals("HELLO", file.getFilename());
		assertEquals("HELLO FROM A DOS-ORDER 800K IMAGE", new String(file.getFileData(), StandardCharsets.US_ASCII));
	}

	@Test
	public void prodosOrderStillReadsAsBefore() throws Exception {
		Path path = universalImage(prodosDisk(), 1);
		DiskFactory.Context ctx = Disks.inspect(Sources.create(path).orElseThrow());
		assertEquals(1, ctx.disks.size());
		assertEquals("HELLO", ctx.disks.get(0).getFiles().get(0).getFilename());
	}

	@Test
	public void pascalVolumeInDosOrderIsAFileStore() throws Exception {
		Source source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "new-disk").get();
		PascalFormatDisk.create("disk.po", "LESSON", new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE));
		Path path = universalImage(prodosOrderToDosOrder(source.readAllBytes().asBytes()), 0);
		DiskFactory.Context disks = Disks.inspect(Sources.create(path).orElseThrow());
		assertEquals(1, disks.disks.size());
		assertTrue(disks.disks.get(0).getDiskName().contains("LESSON"), disks.disks.get(0).getDiskName());
		FileStoreFactory.Context ctx = FileStores.inspect(Sources.create(path).orElseThrow());
		assertTrue(ctx.fileStores.stream().map(FileStore::getLabel).anyMatch(label -> label.contains("LESSON")),
				() -> ctx.fileStores.stream().map(FileStore::getLabel).toList() + " " + ctx.messages);
	}
}
