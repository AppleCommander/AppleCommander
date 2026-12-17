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
package org.applecommander.os.gamedos;

import org.applecommander.device.TrackSectorDevice;
import org.applecommander.exception.DirectoryFullException;
import org.applecommander.exception.FileExistsException;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.WritableDirectory;
import org.applecommander.transfer.ProdosAttributes;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;

public class GameDOSDirectory implements WritableDirectory, GameDOSConstants {
    private final GameDOSFileStore fileStore;
    private final TrackSectorDevice device;

    GameDOSDirectory(GameDOSFileStore fileStore) {
        this.fileStore = fileStore;
        this.device = fileStore.get(TrackSectorDevice.class).orElseThrow();
    }

    @Override
    public GameDOSFileStore getFileStore() {
        return fileStore;
    }

    @Override
    public String getName() {
        return fileStore.getLabel();
    }

    @Override
    public List<FileEntry> getFiles() {
        List<FileEntry> files = new ArrayList<>();
        for (int i=0; i<DIRECTORY_SIZE; i++) {
            DataBuffer data = device.readSector(DIRECTORY_TRACK, DIRECTORY_SECTOR+i);
            for (int offset=0; offset<data.limit(); offset+= GameDOSFileEntry.ENTRY_SIZE) {
                if (data.getUnsignedByte(offset) != 0) {
                    files.add(new GameDOSFileEntry(this, DIRECTORY_SECTOR+i, offset));
                }
            }
        }
        return files;
    }

    /// Create a file. By definition, any file created is a `WritableFileEntry`.
    @Override
    public GameDOSFileEntry createFile(String fileName) {
        for (int i=0; i<DIRECTORY_SIZE; i++) {
            DataBuffer data = device.readSector(DIRECTORY_TRACK, DIRECTORY_SECTOR+i);
            for (int offset=0; offset<data.limit(); offset+= GameDOSFileEntry.ENTRY_SIZE) {
                GameDOSFileEntry fileEntry = new GameDOSFileEntry(this, DIRECTORY_SECTOR+i, offset);
                if (data.getUnsignedByte(offset) == 0) {
                    fileEntry.setName(fileName);
                    fileStore.notifyChangeListeners(FileStore.ChangeType.FILE_CREATED);
                    return fileEntry;
                }
                else if (fileName.equalsIgnoreCase(fileEntry.getName())) {
                    throw new FileExistsException("file '%s' already exists", fileName);
                }
            }
        }
        throw new DirectoryFullException("there are no more directory entries available on this disk");
    }

    /// Create a file given the supplied ProDOS attributes. This is expected to handle
    /// setting all appropriate `FileEntry` attributes that align. File type should be
    /// converted, dates applied, etc.
    @Override
    public GameDOSFileEntry createFrom(ProdosAttributes prodosAttributes) {
        GameDOSFileEntry fileEntry = createFile(prodosAttributes.name());
        fileEntry.setMeta(prodosAttributes.auxType());
        String fileType = switch (prodosAttributes.fileType()) {
            case ProdosAttributes.BAS -> {
                // Meta = end of code addr for Applesoft
                prodosAttributes.dataFork().ifPresent(dataFork -> fileEntry.setMeta(dataFork.limit()));
                yield "A";
            }
            case ProdosAttributes.TXT -> "T";
            case ProdosAttributes.INT -> "I";
            default -> "B";
        };
        fileEntry.setFiletype(fileType);
        prodosAttributes.dataFork().ifPresent(fileEntry::setDataFork);
        prodosAttributes.resourceFork().ifPresent(fileEntry::setResourceFork);
        return fileEntry;
    }

    /// Delete a file.
    @Override
    public void deleteFile(FileEntry fileEntry) {
        GameDOSFileEntry file = (GameDOSFileEntry) fileEntry;
        // Just need to reset the file type to $00.
        file.modifyEntry(data -> data.putByte(0,0));
        fileStore.notifyChangeListeners(FileStore.ChangeType.FILE_DELETED);
    }
}
