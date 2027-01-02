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
import com.webcodepro.applecommander.storage.FileEntry;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A tree file whose master index has an empty entry (a sparse stretch of
 * 128 KB) must read back with zeros in that stretch and every later byte at
 * its own offset, not shifted down.
 */
public class ProdosSparseTreeFileTest {
    private static final int STRETCH = 0x100 * DiskConstants.BLOCK_SIZE;   // 128 KB per index block

    @Test
    public void emptyMasterIndexEntryReadsAsZeros() throws Exception {
        Source source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "sparse").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create("sparse.po", "SPARSE", device)[0];

        byte[] data = new byte[STRETCH * 2 + 1000];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) (1 + (i / DiskConstants.BLOCK_SIZE) % 250);   // never zero
        }
        FileEntry entry = disk.createFile();
        entry.setFilename("SPARSE");
        entry.setFiletype("BIN");
        entry.setFileData(data);
        ProdosFileEntry prodosEntry = (ProdosFileEntry) entry;
        assertTrue(prodosEntry.isTreeFile());

        // Make the middle 128 KB sparse: clear the second master index entry.
        int masterBlock = prodosEntry.getKeyPointer();
        byte[] master = disk.readBlock(masterBlock);
        master[1] = 0;
        master[1 + 0x100] = 0;
        disk.writeBlock(masterBlock, master);

        byte[] read = disk.getFileData(entry);
        assertEquals(data.length, read.length);
        for (int i = 0; i < read.length; i++) {
            byte expected = (i >= STRETCH && i < STRETCH * 2) ? 0 : data[i];
            if (read[i] != expected) {
                assertEquals(expected, read[i], "byte at offset " + i);
            }
        }
    }
}
