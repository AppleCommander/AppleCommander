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
package com.webcodepro.applecommander.storage.os.prodos;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.util.AppleUtil;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.os.DiskCheck;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The disk check runs its block allocation scan on a volume holding a GS/OS extended file
 * (storage type $5) and accounts for the extended key block and both forks, as ProDOS 8
 * Technical Note #25 describes them. Every volume is built in the test.
 */
public class ProdosDiskCheckExtendedFileTest {
    private BlockDevice device;
    private ProdosFormatDisk disk;
    private ProdosFileEntry forked;

    @BeforeEach
    public void buildVolume() throws Exception {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "extended").get();
        device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        disk = ProdosFormatDisk.create("extended.po", "EXTENDED", device)[0];
        forked = disk.createFile();
        forked.setFilename("FORKED");
        forked.setFiletype("BIN");
        forked.setFileData(pattern(700, 3), pattern(100, 5));   // sapling data fork, seedling resource fork
        ProdosFileEntry plain = disk.createFile();
        plain.setFilename("PLAIN");
        plain.setFiletype("TXT");
        plain.setFileData(pattern(1300, 7));
        assertTrue(forked.isExtendedFile());
    }

    @Test
    public void volumeWithAnExtendedFileHasNoFindings() throws Exception {
        List<DiskCheck.Finding> findings = new ProdosDiskCheck(disk, device).scan();
        assertEquals(List.of(), findings);
    }

    @Test
    public void freedResourceForkBlockIsReported() throws Exception {
        int resourceBlock = miniEntryKeyBlock(0x100);
        freeBlock(resourceBlock);
        assertSingleAllocationError(resourceBlock);
    }

    @Test
    public void freedDataForkIndexBlockIsReported() throws Exception {
        assertEquals(0x02, extendedKeyBlock()[0x000] & 0x0f, "the data fork is a sapling");
        int dataIndexBlock = miniEntryKeyBlock(0x000);
        freeBlock(dataIndexBlock);
        assertSingleAllocationError(dataIndexBlock);
    }

    @Test
    public void freedExtendedKeyBlockIsReported() throws Exception {
        freeBlock(forked.getKeyPointer());
        assertSingleAllocationError(forked.getKeyPointer());
    }

    private byte[] extendedKeyBlock() {
        return device.readBlock(forked.getKeyPointer()).asBytes();
    }

    private int miniEntryKeyBlock(int offset) {
        return AppleUtil.getWordValue(extendedKeyBlock(), offset + 1);
    }

    private void freeBlock(int block) {
        byte[] bitmap = disk.readVolumeBitMap();
        disk.setBlockFree(bitmap, block);
        disk.writeVolumeBitMap(bitmap);
    }

    private void assertSingleAllocationError(int block) throws Exception {
        List<DiskCheck.Finding> findings = new ProdosDiskCheck(disk, device).scan();
        assertEquals(1, findings.size(), findings.toString());
        assertEquals(ProdosDiskCheck.ALLOCATION, findings.getFirst().classification());
        assertEquals("There are block allocation errors for: [" + block + "].", findings.getFirst().description());
    }

    private static byte[] pattern(int length, int seed) {
        byte[] data = new byte[length];
        for (int i=0; i<length; i++) data[i] = (byte) (i * 7 + seed);
        return data;
    }
}
