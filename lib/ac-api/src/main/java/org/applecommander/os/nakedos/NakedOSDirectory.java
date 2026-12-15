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
package org.applecommander.os.nakedos;

import org.applecommander.filestore.Directory;
import org.applecommander.filestore.FileEntry;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;

public class NakedOSDirectory implements Directory, NakedOSConstants {
    private final NakedOSFileStore fileStore;

    NakedOSDirectory(NakedOSFileStore fileStore) {
        this.fileStore = fileStore;
    }

    /// Returns the FileStore that this Directory belongs to.
    @Override
    public NakedOSFileStore getFileStore() {
        return fileStore;
    }

    /// Returns the name of this directory.
    @Override
    public String getName() {
        return "NakedOS";
    }

    /// Return all entries that are stored in this directory.
    @Override
    public List<FileEntry> getFiles() {
        DataBuffer catalog = fileStore.readCatalog();
        catalog.position(0);
        int[] sectors = new int[256];
        while (catalog.hasRemaining()) {
            int n = catalog.readUnsignedByte();
            sectors[n]++;
        }
        List<FileEntry> files = new ArrayList<>();
        for (int i = 0; i < sectors.length; i++) {
            if (i ==0 || i == 0xfe || i == 0xff) {
                // 0x00: Illegal value
                // 0xfe: Reserved
                // 0xff: Free
                continue;
            }
            if (sectors[i] > 0) {
                files.add(new NakedOSFileEntry(this, i));
            }
        }
        return files;
    }
}
