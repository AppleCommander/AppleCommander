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
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GS/OS mixed-case file, directory and volume names (GS/OS Technical Note #8).
 */
public class ProdosMixedCaseNameTest {
    /** Block offset of the first file entry in a directory block. */
    private static final int FIRST_ENTRY = 4 + ProdosCommonEntry.ENTRY_LENGTH;
    private static final int VOLUME_DIRECTORY_BLOCK = 2;

    private BlockDevice device;
    private ProdosFormatDisk disk;

    @BeforeEach
    public void setUp() {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "mixed-case").get();
        device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        disk = ProdosFormatDisk.create("mixed-case.po", "MixedVol", device)[0];
    }

    @Test
    public void testCaseBitsEncoding() {
        assertEquals(0xb9c0, ProdosCommonEntry.getGsosCaseBits("Desk.Accs"));
        assertEquals(0, ProdosCommonEntry.getGsosCaseBits("DESK.ACCS"));
        assertEquals(0xffff, ProdosCommonEntry.getGsosCaseBits("abcdefghijklmno"));
        assertEquals("Desk.Accs", ProdosCommonEntry.applyGsosCaseBits("DESK.ACCS", 0xb9c0));
        // Bit 15 clear means no GS/OS case information
        assertEquals("DESK.ACCS", ProdosCommonEntry.applyGsosCaseBits("DESK.ACCS", 0x39c0));
    }

    @Test
    public void testVolumeName() {
        byte[] block = disk.readBlock(VOLUME_DIRECTORY_BLOCK);
        assertEquals("MIXEDVOL", AppleUtil.getProdosString(block, 4));
        // Volume header keeps the flags at block offset $1A (entry offset $16)
        assertEquals(0xbd80, AppleUtil.getWordValue(block, 4 + 0x16));
        // ... and leaves the version bytes alone
        assertEquals(0, AppleUtil.getWordValue(block, 4 + 0x1c));
        assertEquals("/MixedVol/", disk.getDiskName());
        assertEquals("/MixedVol/", reload().getDiskName());

        disk.setDiskName("UPPER");
        block = disk.readBlock(VOLUME_DIRECTORY_BLOCK);
        assertEquals(0, AppleUtil.getWordValue(block, 4 + 0x16));
        assertEquals("/UPPER/", disk.getDiskName());
    }

    @Test
    public void testFileName() throws Exception {
        ProdosFileEntry file = disk.createFile();
        file.setFilename("Desk.Accs");
        file.setFiletype("BIN");
        file.setFileData(new byte[] { 1, 2, 3 });

        byte[] block = disk.readBlock(VOLUME_DIRECTORY_BLOCK);
        // ProDOS 8 sees the uppercase name
        assertEquals("DESK.ACCS", AppleUtil.getProdosString(block, FIRST_ENTRY));
        // version ($1C) = low byte, min_version ($1D) = high byte
        assertEquals((byte)0xc0, block[FIRST_ENTRY + 0x1c]);
        assertEquals((byte)0xb9, block[FIRST_ENTRY + 0x1d]);
        assertEquals("Desk.Accs", file.getFilename());

        FileEntry reloaded = reload().getFiles().get(0);
        assertEquals("Desk.Accs", reloaded.getFilename());
        assertArrayEquals(new byte[] { 1, 2, 3 }, reloaded.getFileData());
    }

    @Test
    public void testRenameToUppercaseClearsFlags() throws Exception {
        ProdosFileEntry file = disk.createFile();
        file.setFilename("Hello");
        assertEquals(0x8000 | 0x3c00, file.getGsosCaseBits());
        file.setFilename("HELLO");
        assertEquals(0, file.getGsosCaseBits());
        assertEquals("HELLO", file.getFilename());
    }

    @Test
    public void testUppercaseNameKeepsVersionBytes() throws Exception {
        ProdosFileEntry file = disk.createFile();
        file.setProdosVersion(0x01);
        file.setMinimumProdosVersion(0x00);
        file.setFilename("HELLO");
        assertEquals(0x01, file.getProdosVersion());
        assertEquals(0x00, file.getMinimumProdosVersion());
    }

    @Test
    public void testReadGsosWrittenEntry() throws Exception {
        ProdosFileEntry file = disk.createFile();
        file.setFilename("SYSTEM.SETUP");
        // Simulate an entry written by GS/OS: flags $BE78 = "System.Setup"
        byte[] block = disk.readBlock(VOLUME_DIRECTORY_BLOCK);
        block[FIRST_ENTRY + 0x1c] = (byte)0x78;
        block[FIRST_ENTRY + 0x1d] = (byte)0xbe;
        disk.writeBlock(VOLUME_DIRECTORY_BLOCK, block);
        assertEquals("System.Setup", reload().getFiles().get(0).getFilename());
    }

    @Test
    public void testSubdirectoryName() throws Exception {
        ProdosDirectoryEntry dir = (ProdosDirectoryEntry) disk.createDirectory("SubDir");
        ProdosFileEntry file = dir.createFile();
        file.setFilename("ReadMe");
        file.setFiletype("TXT");
        file.setFileData("Synthetic text".getBytes());

        byte[] block = disk.readBlock(VOLUME_DIRECTORY_BLOCK);
        assertEquals("SUBDIR", AppleUtil.getProdosString(block, FIRST_ENTRY));
        assertEquals(0x8000 | 0x3000 | 0x0600, AppleUtil.getWordValue(block, FIRST_ENTRY + 0x1c));

        // Subdirectory header carries the same flags in its version bytes
        int keyBlock = dir.getKeyPointer();
        byte[] header = disk.readBlock(keyBlock);
        assertEquals(0xe, (header[4] & 0xf0) >> 4);
        assertEquals("SUBDIR", AppleUtil.getProdosString(header, 4));
        assertEquals(0x8000 | 0x3000 | 0x0600, AppleUtil.getWordValue(header, 4 + 0x1c));
        assertEquals("SubDir", dir.getSubdirectoryHeader().getSubdirectoryName());

        ProdosFormatDisk again = reload();
        ProdosDirectoryEntry dir2 = (ProdosDirectoryEntry) again.getFiles().get(0);
        assertEquals("SubDir", dir2.getFilename());
        List<FileEntry> files = dir2.getFiles();
        assertEquals(1, files.size());
        assertEquals("ReadMe", files.get(0).getFilename());
        assertArrayEquals("Synthetic text".getBytes(), files.get(0).getFileData());
    }

    @Test
    public void testAppleWorksFileKeepsAuxtypeCase() throws Exception {
        ProdosFileEntry file = disk.createFile();
        file.setFiletype("AWP");
        file.setFilename("MyLetter");
        // AppleWorks flags: bit 7 of low byte = first character
        assertEquals(0x005f, file.getAuxiliaryType() & 0xffff);
        assertEquals(0x8000 | 0x2f80, file.getGsosCaseBits());
        assertEquals("MyLetter", file.getFilename());
    }

    private ProdosFormatDisk reload() {
        return new ProdosFormatDisk("mixed-case.po", device);
    }
}
