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
package org.applecommander.javafx.content;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskFileStoreAdapter;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/// A file is found again by its key (so double-clicking it twice shows one window), and a file no
/// viewer knows says so. Disk made in code.
public class FileContentWindowKeyTest {
    @Test
    public void sameFileSameKeyAndDataOnlyNote() throws Exception {
        ProdosFormatDisk disk = ProdosFormatDisk.create("k.po", "KEYS", new ProdosOrderedBlockDevice(
                DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "k").get(), BlockDevice.STANDARD_BLOCK_SIZE))[0];
        ProdosFileEntry icons = disk.createFile();
        icons.setFilename("ICONS");
        icons.setFiletype(0xca);
        icons.setFileData(new byte[] { 1, 2, 3 });
        FileStore store = new DiskFileStoreAdapter(disk);

        FileEntry first = store.getRootDirectory().getFiles().getFirst();
        FileEntry again = store.getRootDirectory().getFiles().getFirst();
        assertNotSame(first, again);                    // a new listing builds new entries
        assertEquals(FileContentWindow.keyOf(first), FileContentWindow.keyOf(again));
        assertTrue(FileContentWindow.keyOf(first).endsWith("ICONS"));
        assertEquals("No viewer for file type ICN ($CA); shown as data", FileContentWindow.dataOnlyNote(first));
    }
}
