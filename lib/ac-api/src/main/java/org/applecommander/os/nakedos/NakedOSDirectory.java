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

import org.applecommander.converter.NakedOSSymbolTable;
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
import java.util.Optional;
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
        Optional<Integer> named = NakedOSFileEntry.fileNumberOf(fileName);
        Optional<NakedOSSymbolTable> symbols = fileStore.get(NakedOSSymbolTable.class);
        boolean keepName = named.isEmpty() && symbols.isPresent() && isSymbol(fileName);
        if (named.isPresent()) {
            fileNumber = named.get();
        }
        else {
            Set<Integer> fileNumbers = new HashSet<>();
            DataBuffer catalog = fileStore.readCatalog();
            catalog.position(0);
            while (catalog.hasRemaining()) {
                fileNumbers.add(catalog.readUnsignedByte());
            }
            // A name the symbol table already gives a free file number takes that number.
            Optional<Integer> symbolNumber = keepName
                    ? symbols.get().findEntry(fileName)
                        .map(NakedOSSymbolTable.Entry::getValue)
                        .filter(v -> v > 0xdf00 && v < 0xdffe && !fileNumbers.contains(v - 0xdf00))
                        .map(v -> v - 0xdf00)
                    : Optional.empty();
            if (symbolNumber.isPresent()) {
                fileNumber = symbolNumber.get();
            }
            else if (keepName && symbols.get().findEntry(fileName).isPresent()) {
                keepName = false;   // the name belongs to something else (COUT, or a file on disk)
            }
            if (symbolNumber.isEmpty()) {
                fileNumber = freeNumber(fileNumber, fileNumbers, symbols.orElse(null));
            }
        }
        NakedOSFileEntry fileEntry = new NakedOSFileEntry(this, fileNumber);
        // NakedOS lists a file under its symbol in Super-Mon's symbol table, or else as DFxx.
        // A name the table can hold is written there; any other name is not kept (DFxx).
        if (keepName) {
            fileStore.setFileSymbol(fileNumber, fileName);
        }
        fileStore.notifyChangeListeners(FileStore.ChangeType.FILE_CREATED);
        return fileEntry;
    }

    /// The first file number from `start` that is not in use, preferring one with no symbol
    /// (so a new file is not listed under an old name); a symbol's number when none is left.
    private static int freeNumber(int start, Set<Integer> inUse, NakedOSSymbolTable symbols) {
        for (int pass = (symbols == null ? 1 : 0); pass < 2; pass++) {
            for (int n = start; n < 0xfe; n++) {
                if (!inUse.contains(n) && (pass == 1 || symbols.findEntry(0xdf00 + n).isEmpty())) {
                    return n;
                }
            }
        }
        throw new DirectoryFullException();
    }

    /// Whether Super-Mon's symbol table can hold this name (3 to 9 letters and digits).
    static boolean isSymbol(String name) {
        try {
            NakedOSSymbolTable.encode(name);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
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
