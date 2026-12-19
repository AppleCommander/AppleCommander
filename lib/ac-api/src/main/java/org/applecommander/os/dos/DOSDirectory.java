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
package org.applecommander.os.dos;

import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.Directory;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;

import static org.applecommander.os.dos.DOSHelper.ContinuationFlag;
import static org.applecommander.os.dos.DOSHelper.followCatalog;

public class DOSDirectory implements Directory, DOSConstants {
    private final DOSFileStore fileStore;
    private final TrackSectorDevice device;

    DOSDirectory(DOSFileStore fileStore) {
        this.fileStore = fileStore;
        this.device = fileStore.get(TrackSectorDevice.class).orElseThrow();
    }

    /// Returns the FileStore that this Directory belongs to.
    @Override
    public FileStore getFileStore() {
        return fileStore;
    }

    /// Returns the name of this directory.
    @Override
    public String getName() {
        DataBuffer vtoc = fileStore.readVTOC();
        int volumeNumber = vtoc.getUnsignedByte(VTOC_VOLUME_NUMBER);
        return String.format("DISK VOLUME %d", volumeNumber);
    }

    /// Return all entries that are stored in this directory.
    @Override
    public List<FileEntry> getFiles() {
        DataBuffer vtoc = fileStore.readVTOC();
        int track = vtoc.getUnsignedByte(VTOC_CATALOG_TRACK);
        int sector = vtoc.getUnsignedByte(VTOC_CATALOG_SECTOR);
        List<FileEntry> list = new ArrayList<>();
        followCatalog(track, sector, device, (t,s) -> {
            DataBuffer catalog = device.readSector(t, s);
            catalog.position(CATALOG_FIRST_ENTRY);
            while (catalog.hasRemaining()) {
                int offset = catalog.position();
                DataBuffer entry = catalog.readBuffer(ENTRY_LENGTH);
                if (entry.getUnsignedByte(ENTRY_TS_TRACK) == 0) {
                    // We're done. DOS does not read past this point, so it's pointless to continue looking for
                    // a file.
                    return ContinuationFlag.FINISH;
                }
                list.add(new DOSFileEntry(this, t, s, offset));
            }
            return ContinuationFlag.CONTINUE;
        });
        return list;
    }
}
