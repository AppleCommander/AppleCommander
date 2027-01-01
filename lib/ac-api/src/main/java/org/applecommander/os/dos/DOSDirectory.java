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
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.WritableDirectory;
import org.applecommander.os.dos.DOSLinkFollower.ContinuationFlag;
import org.applecommander.usage.SectorAllocator;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;

public class DOSDirectory implements WritableDirectory, DOSConstants {
    private final DOSFileStore fileStore;
    private final TrackSectorDevice device;

    DOSDirectory(DOSFileStore fileStore) {
        this.fileStore = fileStore;
        this.device = fileStore.get(TrackSectorDevice.class).orElseThrow();
    }

    /// Returns the FileStore that this Directory belongs to.
    @Override
    public DOSFileStore getFileStore() {
        return fileStore;
    }

    /// Returns the name of this directory.
    @Override
    public String getName() {
        int volumeNumber = fileStore.getVTOC().getUnsignedByte(VTOC_VOLUME_NUMBER);
        return String.format("DISK VOLUME %d", volumeNumber);
    }

    /// Return all entries that are stored in this directory.
    @Override
    public List<FileEntry> getFiles() {
        DataBuffer vtoc = fileStore.getVTOC();
        int track = vtoc.getUnsignedByte(NEXT_TRACK);
        int sector = vtoc.getUnsignedByte(NEXT_SECTOR);
        List<FileEntry> list = new ArrayList<>();
        DOSLinkFollower follower = new DOSLinkFollower(device);
        follower.follow(track, sector, (t,s, data) -> {
            data.position(CATALOG_FIRST_ENTRY);
            while (data.hasRemaining()) {
                int offset = data.position();
                DataBuffer entry = data.readBuffer(ENTRY_LENGTH);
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

    /// Delete a file.
    @Override
    public void deleteFile(FileEntry fileEntry) {
        DOSFileEntry file = (DOSFileEntry) fileEntry;
        // Free both the file sectors and the sector index sector.
        SectorAllocator allocator = fileStore.get(SectorAllocator.class).orElseThrow();
        file.getFileSectors(true).forEach(allocator::markFree);
        fileStore.writeVTOC();
        // Mark file as deleted (AFTER we free sectors).
        file.modifyEntry(entry -> {
            entry.putByte(ENTRY_FILE_NAME+ENTRY_NAME_LENGTH-1, entry.getUnsignedByte(ENTRY_TS_TRACK));
            entry.putByte(ENTRY_TS_TRACK, 0xff);
        });
        // Tell everyone about it.
        fileStore.notifyChangeListeners(FileStore.ChangeType.FILE_DELETED);
    }
}
