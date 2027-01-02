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

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskException;
import com.webcodepro.applecommander.storage.FileEntry;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** {@link ProdosFormatDisk#reorderDirectory} moves directory entries without moving file data. */
public class ProdosReorderDirectoryTest {
    private BlockDevice device;

    private ProdosFormatDisk newDisk() {
        Source source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "new-disk").get();
        device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        return ProdosFormatDisk.create("reorder.po", "TEST", device)[0];
    }
    private static void file(DirectoryEntry dir, String name, int filetype, int fill) throws DiskException {
        FileEntry entry = dir.createFile();
        entry.setFilename(name);
        entry.setFiletype(ProdosFormatDisk.getFiletype(filetype));
        byte[] data = new byte[700];
        java.util.Arrays.fill(data, (byte) fill);
        entry.setFileData(data);
    }
    private static List<String> names(DirectoryEntry dir) throws DiskException {
        return dir.getFiles().stream().filter(e -> !e.isDeleted()).map(FileEntry::getFilename).toList();
    }

    @Test
    public void namedEntriesComeFirstAndOthersKeepTheirOrder() throws Exception {
        ProdosFormatDisk disk = newDisk();
        file(disk, "BASIC.SYSTEM", 0xff, 1);
        file(disk, "README", 0x04, 2);
        file(disk, "QUIT.SYSTEM", 0xff, 3);
        file(disk, "STARTUP", 0xfc, 4);

        disk.reorderDirectory(disk, List.of("quit.system", "STARTUP"));

        assertEquals(List.of("QUIT.SYSTEM", "STARTUP", "BASIC.SYSTEM", "README"), names(disk));
        for (FileEntry entry : disk.getFiles()) {
            byte expected = switch (entry.getFilename()) {
                case "BASIC.SYSTEM" -> 1; case "README" -> 2; case "QUIT.SYSTEM" -> 3; default -> 4;
            };
            byte[] data = entry.getFileData();
            assertEquals(700, data.length, entry.getFilename());
            assertEquals(expected, data[699], entry.getFilename());
        }
        assertTrue(new ProdosDiskCheck(disk, device).scan().isEmpty());
    }

    @Test
    public void movedSubdirectoryHeaderPointsAtItsNewEntry() throws Exception {
        ProdosFormatDisk disk = newDisk();
        for (int i = 1; i <= 14; i++) {
            file(disk, String.format("FILE%02d", i), 0x06, i);	// fills the key block, spills into the next
        }
        DirectoryEntry apps = disk.createDirectory("APPS");
        file(apps, "INSIDE", 0x06, 0x55);

        disk.reorderDirectory(disk, List.of("APPS"));

        assertEquals("APPS", names(disk).getFirst());
        ProdosDirectoryEntry moved = (ProdosDirectoryEntry) disk.getFiles().getFirst();
        byte[] header = disk.readBlock(moved.getSubdirectoryHeader().getFileEntryBlock());
        assertEquals(2, (header[4 + 0x23] & 0xff) | (header[4 + 0x24] & 0xff) << 8, "parent_pointer");
        assertEquals(2, header[4 + 0x25], "parent_entry: the first after the volume header");
        assertEquals(List.of("INSIDE"), names(moved));
        assertEquals(0x55, moved.getFiles().getFirst().getFileData()[0]);
        assertTrue(new ProdosDiskCheck(disk, device).scan().isEmpty(),
                () -> String.valueOf(assertDoesNotThrow(() -> new ProdosDiskCheck(disk, device).scan())));
    }

    @Test
    public void subdirectoryCanBeReordered() throws Exception {
        ProdosFormatDisk disk = newDisk();
        DirectoryEntry apps = disk.createDirectory("APPS");
        file(apps, "ONE", 0x06, 1);
        file(apps, "TWO", 0x06, 2);

        disk.reorderDirectory(apps, List.of("TWO"));

        DirectoryEntry reread = (DirectoryEntry) disk.getFiles().getFirst();
        assertEquals(List.of("TWO", "ONE"), names(reread));
    }

    @Test
    public void unknownOrRepeatedNameChangesNothing() throws Exception {
        ProdosFormatDisk disk = newDisk();
        file(disk, "ONE", 0x06, 1);
        file(disk, "TWO", 0x06, 2);

        assertThrows(IllegalArgumentException.class, () -> disk.reorderDirectory(disk, List.of("TWO", "NOPE")));
        assertThrows(IllegalArgumentException.class, () -> disk.reorderDirectory(disk, List.of("TWO", "TWO")));

        assertEquals(List.of("ONE", "TWO"), names(disk));
    }
}
