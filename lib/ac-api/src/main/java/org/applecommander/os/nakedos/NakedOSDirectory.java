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

import org.applecommander.exception.DirectoryFullException;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.WritableDirectory;
import org.applecommander.filestore.WritableFileEntry;
import org.applecommander.transfer.ProdosAttributes;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class NakedOSDirectory implements WritableDirectory, NakedOSConstants {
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
            if (i == SECTOR_INVALID || i == SECTOR_RESERVED || i == SECTOR_FREE) {
                continue;
            }
            if (sectors[i] > 0) {
                files.add(new NakedOSFileEntry(this, i));
            }
        }
        return files;
    }

    /// Create a file. By definition, any file created is a `WritableFileEntry`.
    @Override
    public NakedOSFileEntry createFile(String fileName) {
        int fileNumber = 0x20;  // Completely arbitrary. But we know DF01-DF10 seem to be "reserved".
        if (fileName.startsWith("DF") && fileName.length() == 4
                && Character.isDigit(fileName.charAt(2)) && Character.isDigit(fileName.charAt(3))) {
            fileNumber = Integer.parseInt(fileName.substring(2), 16);
        }
        else {
            Set<Integer> fileNumbers = new HashSet<>();
            DataBuffer catalog = fileStore.readCatalog();
            catalog.position(0);
            while (catalog.hasRemaining()) {
                fileNumbers.add(catalog.readUnsignedByte());
            }
            while (fileNumbers.contains(fileNumber)) {
                fileNumber++;
                if (fileNumber >= 0xfe) {
                    throw new DirectoryFullException();
                }
            }
        }
        NakedOSFileEntry fileEntry = new NakedOSFileEntry(this, fileNumber);
        fileEntry.setName(fileName);
        fileStore.notifyChangeListeners(FileStore.ChangeType.FILE_CREATED);
        return fileEntry;
    }

    /// Create a file given the supplied ProDOS attributes. This is expected to handle
    /// setting all appropriate `FileEntry` attributes that align. File type should be
    /// converted, dates applied, etc.
    @Override
    public WritableFileEntry createFrom(ProdosAttributes prodosAttributes) {
        NakedOSFileEntry fileEntry = createFile(prodosAttributes.name());
        prodosAttributes.dataFork().ifPresent(fileEntry::setDataFork);
        return fileEntry;
    }

    /// Delete a file.
    @Override
    public void deleteFile(FileEntry fileEntry) {
        NakedOSFileEntry file = (NakedOSFileEntry) fileEntry;
        DataBuffer catalog = fileStore.readCatalog();
        for (int i=0; i<catalog.limit(); i++) {
            if (catalog.getUnsignedByte(i) == file.getFileNumber()) {
                catalog.putByte(i, SECTOR_FREE);
            }
        }
        fileStore.writeCatalog();
        fileStore.notifyChangeListeners(FileStore.ChangeType.FILE_DELETED);
    }
}
