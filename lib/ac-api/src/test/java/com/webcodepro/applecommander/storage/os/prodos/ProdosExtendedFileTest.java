/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2002-2026 by Robert Greene and others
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
package com.webcodepro.applecommander.storage.os.prodos;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.util.AppleUtil;
import com.webcodepro.applecommander.util.readerwriter.FileEntryReader;
import com.webcodepro.applecommander.util.readerwriter.FileEntryWriter;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GS/OS extended files (storage type $5) per ProDOS 8 Technical Note #25.
 */
public class ProdosExtendedFileTest {
    /** Block offset of the first file entry in a directory block. */
    private static final int FIRST_ENTRY = 4 + ProdosCommonEntry.ENTRY_LENGTH;
    private static final int VOLUME_DIRECTORY_BLOCK = 2;

    private BlockDevice device;

    private ProdosFormatDisk newDisk(int size) {
        Source source = DataBufferSource.create(size, "extended").get();
        device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        return ProdosFormatDisk.create("extended.po", "EXTENDED", device)[0];
    }

    private static byte[] pattern(int length, int seed) {
        byte[] data = new byte[length];
        for (int i=0; i<length; i++) {
            data[i] = (byte)(i * 7 + seed + (i >> 9));
        }
        return data;
    }

    @Test
    public void testDirectoryEntryAndExtendedKeyBlock() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        int freeBefore = disk.getFreeBlocks();
        byte[] data = pattern(700, 1);       // sapling: 2 data blocks + 1 index block
        byte[] resource = pattern(100, 2);   // seedling: 1 block

        ProdosFileEntry file = disk.createFile();
        file.setFilename("FORKED");
        file.setFiletype("BIN");
        file.setFileData(data, resource);

        byte[] block = disk.readBlock(VOLUME_DIRECTORY_BLOCK);
        assertEquals(0x5, (block[FIRST_ENTRY] & 0xf0) >> 4);
        assertEquals(0x000200, AppleUtil.get3ByteValue(block, FIRST_ENTRY + 0x15));
        assertEquals(5, AppleUtil.getWordValue(block, FIRST_ENTRY + 0x13));
        assertEquals(freeBefore - 5, disk.getFreeBlocks());

        int keyBlock = AppleUtil.getWordValue(block, FIRST_ENTRY + 0x11);
        byte[] extended = disk.readBlock(keyBlock);
        // data fork mini-entry
        assertEquals(2, extended[0x00]);
        assertNotEquals(keyBlock, AppleUtil.getWordValue(extended, 0x01));
        assertEquals(3, AppleUtil.getWordValue(extended, 0x03));
        assertEquals(700, AppleUtil.get3ByteValue(extended, 0x05));
        // no Finder information (no API supplies it)
        for (int i=0x08; i<0x2c; i++) {
            assertEquals(0, extended[i], "Finder info byte " + i);
        }
        // resource fork mini-entry
        assertEquals(1, extended[0x100]);
        assertNotEquals(keyBlock, AppleUtil.getWordValue(extended, 0x101));
        assertEquals(1, AppleUtil.getWordValue(extended, 0x103));
        assertEquals(100, AppleUtil.get3ByteValue(extended, 0x105));

        assertTrue(file.isExtendedFile());
        assertEquals(700, file.getSize());
        assertArrayEquals(data, file.getFileData());
        assertArrayEquals(resource, file.getResourceForkData());

        ProdosFileEntry reloaded = (ProdosFileEntry) new ProdosFormatDisk("extended.po", device).getFiles().get(0);
        assertEquals(700, reloaded.getSize());
        assertArrayEquals(data, reloaded.getFileData());
        assertArrayEquals(resource, reloaded.getResourceForkData());

        file.delete();
        assertEquals(freeBefore, disk.getFreeBlocks());
    }

    @Test
    public void testEmptyResourceFork() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        ProdosFileEntry file = disk.createFile();
        file.setFilename("EMPTY.RES");
        file.setFileData(new byte[0], new byte[0]);

        byte[] block = disk.readBlock(VOLUME_DIRECTORY_BLOCK);
        assertEquals(3, AppleUtil.getWordValue(block, FIRST_ENTRY + 0x13));
        int keyBlock = AppleUtil.getWordValue(block, FIRST_ENTRY + 0x11);
        byte[] extended = disk.readBlock(keyBlock);
        int dataKey = AppleUtil.getWordValue(extended, 0x01);
        int resourceKey = AppleUtil.getWordValue(extended, 0x101);
        assertEquals(1, extended[0x00]);
        assertEquals(1, extended[0x100]);
        assertEquals(1, AppleUtil.getWordValue(extended, 0x03));
        assertEquals(1, AppleUtil.getWordValue(extended, 0x103));
        assertEquals(0, AppleUtil.get3ByteValue(extended, 0x05));
        assertEquals(0, AppleUtil.get3ByteValue(extended, 0x105));
        // three distinct blocks: key block, data block, resource block
        assertNotEquals(keyBlock, dataKey);
        assertNotEquals(keyBlock, resourceKey);
        assertNotEquals(dataKey, resourceKey);
        assertEquals(0, file.getSize());
        assertEquals(0, file.getFileData().length);
        assertEquals(0, file.getResourceForkData().length);
    }

    @Test
    public void testTreeForkAndRewrite() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_800KB_DISK);
        int freeBefore = disk.getFreeBlocks();
        byte[] data = pattern(140_000, 3);     // 274 data blocks: tree
        byte[] resource = pattern(1_500, 4);   // 3 data blocks: sapling

        ProdosFileEntry file = disk.createFile();
        file.setFilename("BIG.FORKS");
        file.setFileData(data, resource);

        int expectedBlocks = 1 + (274 + 2 + 1) + (3 + 1);
        assertEquals(expectedBlocks, file.getBlocksUsed());
        assertEquals(freeBefore - expectedBlocks, disk.getFreeBlocks());
        byte[] extended = disk.readBlock(file.getKeyPointer());
        assertEquals(3, extended[0x00]);
        assertEquals(277, AppleUtil.getWordValue(extended, 0x03));
        assertEquals(2, extended[0x100]);
        assertEquals(4, AppleUtil.getWordValue(extended, 0x103));
        assertArrayEquals(data, file.getFileData());
        assertArrayEquals(resource, file.getResourceForkData());

        // Rewriting the file frees the old forks
        byte[] smallData = pattern(10, 5);
        byte[] smallResource = pattern(20, 6);
        file.setFileData(smallData, smallResource);
        assertEquals(3, file.getBlocksUsed());
        assertEquals(freeBefore - 3, disk.getFreeBlocks());
        assertArrayEquals(smallData, file.getFileData());
        assertArrayEquals(smallResource, file.getResourceForkData());

        // Rewriting as a standard file frees both forks too
        file.setFileData(smallData);
        assertFalse(file.isExtendedFile());
        assertEquals(1, file.getBlocksUsed());
        assertEquals(freeBefore - 1, disk.getFreeBlocks());
        assertNull(file.getResourceForkData());
    }

    @Test
    public void testReaderWriter() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        byte[] data = pattern(300, 7);
        byte[] resource = pattern(900, 8);
        FileEntry file = disk.createFile();
        FileEntryWriter writer = FileEntryWriter.get(file);
        writer.setFilename("RW.FORKS");
        writer.setFileData(data, resource);

        FileEntryReader reader = FileEntryReader.get(file);
        assertArrayEquals(data, reader.getFileData().orElseThrow());
        assertArrayEquals(resource, reader.getResourceData().orElseThrow());
        assertEquals(300, reader.getBinaryLength().orElseThrow());

        // A standard file reports no resource fork
        FileEntry plain = disk.createFile();
        FileEntryWriter.get(plain).setFileData(data);
        assertTrue(FileEntryReader.get(plain).getResourceData().isEmpty());
    }
}
