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
package org.applecommander.os;

import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStoreOrganization;
import org.applecommander.filestore.FileStores;
import org.applecommander.os.pascal.PascalDirectory;
import org.applecommander.os.pascal.PascalFileEntry;
import org.applecommander.os.pascal.PascalFileStore;
import org.applecommander.os.pascal.PascalFileStoreFactory;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/// The newer Pascal file store offers a `DiskOptimizer` ("krunch"), as the older
/// `PascalFormatDisk` does, so programs that open disks through `FileStores` can use it.
public class PascalFileStoreOptimizerTest {
    private static byte[] pattern(int length, int seed) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) data[i] = (byte) (seed * 31 + i * 7 + 1);
        return data;
    }

    @Test
    public void gapIsClosedAndDataKept() {
        PascalFileStore store = FileStores.get(PascalFileStoreFactory.class)
                .create(FileStoreOrganization.DISK_16SECTOR_PO, Map.of());
        PascalDirectory root = store.getRootDirectory();
        byte[] first = pattern(1024, 1), second = pattern(1536, 2), third = pattern(2048, 3);
        for (Object[] f : new Object[][] { { "FIRST", first }, { "SECOND", second }, { "THIRD", third } }) {
            PascalFileEntry entry = root.createFile((String) f[0]);
            entry.setType("DATA");
            entry.setDataFork(DataBuffer.wrap((byte[]) f[1]));
        }
        DiskOptimizer optimizer = store.get(DiskOptimizer.class).orElseThrow();
        assertFalse(optimizer.canOptimizeDisk());

        root.deleteFile(find(root, "SECOND"));
        assertTrue(optimizer.canOptimizeDisk());
        optimizer.optimizeDisk();
        assertFalse(optimizer.canOptimizeDisk());

        PascalFileEntry a = find(root, "FIRST");
        PascalFileEntry c = find(root, "THIRD");
        assertEquals(6, a.getFirstBlock());
        assertEquals(a.getLastBlock(), c.getFirstBlock());
        assertArrayEquals(first, a.getDataFork().asBytes());
        assertArrayEquals(third, c.getDataFork().asBytes());
    }

    private static PascalFileEntry find(PascalDirectory root, String name) {
        List<FileEntry> files = root.getFiles();
        return (PascalFileEntry) files.stream().filter(e -> e.getName().trim().equals(name)).findFirst().orElseThrow();
    }
}
