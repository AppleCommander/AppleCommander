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
package com.webcodepro.applecommander.storage.os.pascal;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The disk-level setFileData writes raw bytes, as other formats do; it used to
 * do nothing although Pascal disks report that they can be written.
 */
public class PascalDiskSetFileDataTest {
    private PascalFormatDisk newDisk() {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "raw.po").get();
        BlockDevice blockDevice = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        return PascalFormatDisk.create("raw.po", "RAW", blockDevice)[0];
    }

    @Test
    public void codeFileBytesAreWritten() throws Exception {
        PascalFormatDisk disk = newDisk();
        FileEntry entry = disk.createFile();
        entry.setFilename("DATA");
        entry.setFiletype("data");
        byte[] data = new byte[1300];
        for (int i = 0; i < data.length; i++) data[i] = (byte) (i * 13 + 1);
        disk.setFileData(entry, data);

        assertEquals(1300, entry.getSize());
        byte[] read = disk.getFileData(entry);
        assertArrayEquals(data, java.util.Arrays.copyOf(read, data.length));
    }

    @Test
    public void textFileBytesAreNotConverted() throws Exception {
        PascalFormatDisk disk = newDisk();
        FileEntry entry = disk.createFile();
        entry.setFilename("NOTES.TEXT");
        entry.setFiletype("text");
        // Raw Pascal text: a 1 KB header page, then a line, as stored on the disk.
        byte[] raw = new byte[1024 + 512];
        byte[] line = "HELLO\r".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        System.arraycopy(line, 0, raw, 1024, line.length);
        disk.setFileData(entry, raw);

        byte[] read = disk.getFileData(entry);
        assertArrayEquals(raw, java.util.Arrays.copyOf(read, raw.length));
    }
}
