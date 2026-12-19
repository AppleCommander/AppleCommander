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

import org.applecommander.device.Coordinate;
import org.applecommander.device.Coordinate.TrackAndSectorCoordinate;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.Directory;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.transfer.ProdosAttributes;
import org.applecommander.util.DataBuffer;

import java.util.Optional;

public class DOSFileEntry implements FileEntry, DOSConstants {
    private final DOSDirectory parent;
    private final TrackSectorDevice device;
    private final int catalogTrack;
    private final int catalogSector;
    private final int entryOffset;

    DOSFileEntry(DOSDirectory parent, int catalogTrack, int catalogSector, int entryOffset) {
        this.parent = parent;
        this.catalogTrack = catalogTrack;
        this.catalogSector = catalogSector;
        this.entryOffset = entryOffset;
        this.device = parent.getFileStore().get(TrackSectorDevice.class).orElseThrow();
    }

    public DataBuffer readEntry() {
        return device.readSector(catalogTrack, catalogSector).slice(entryOffset, ENTRY_LENGTH);
    }

    /// The `Directory` that holds this file.
    @Override
    public Directory getParent() {
        return parent;
    }

    /// Indicates if this `FileEntry` is deleted.
    @Override
    public boolean isDeleted() {
        return readEntry().getUnsignedByte(ENTRY_TS_TRACK) == 0xff;
    }

    /// Returns the `FileStore` that this `Entry` originates from.
    @Override
    public FileStore getFileStore() {
        return parent.getFileStore();
    }

    /// Returns the name of this entry: either a directory name or a file name.
    /// This does not contain any directory components -- strictly the name of this entry.
    /// Note that depending on context, this may be a computed field.
    @Override
    public String getName() {
        return readEntry().getFixedLengthString(ENTRY_FILE_NAME, ENTRY_NAME_LENGTH);
    }

    /// Get the track and sector coordinate of the first track/sector list.
    public TrackAndSectorCoordinate getFirstTrackSectorListCoordinate() {
        DataBuffer buffer = readEntry();
        int track = buffer.getUnsignedByte(ENTRY_TS_TRACK);
        int sector = buffer.getUnsignedByte(ENTRY_TS_SECTOR);
        return Coordinate.trackAndSector(track, sector);
    }

    /// Indicates if this file is locked.
    public boolean isLocked() {
        return readEntry().getUnsignedByte(ENTRY_FILE_TYPE) > 0x80;
    }

    /// Get the file type. Note that the second "A" and "B" come across as "X" and "Y". Any file type that has more
    /// than one bit set comes back as a "?".
    public String getFileType() {
        return switch (readEntry().getUnsignedByte(ENTRY_FILE_TYPE) & 0x7f) {
            case 0x00 -> "T";
            case 0x01 -> "I";
            case 0x02 -> "A";
            case 0x04 -> "B";
            case 0x08 -> "S";
            case 0x10 -> "R";
            case 0x20 -> "X";
            case 0x40 -> "Y";
            default -> "?";
        };
    }

    /// Return the number of sectors in this file. Only the low byte is returned, just like DOS.
    public int getSectors() {
        return readEntry().getUnsignedByte(ENTRY_SECTORS);
    }

    /// Returns the size, in bytes, of this item.
    /// It may be approximate (based off a sector count, for instance).
    @Override
    public long getSize() {
        return 0;
    }

    /// Return the file's data.
    /// This does not include any metadata that may be embedded with the file.
    @Override
    public DataBuffer getDataFork() {
        return null;
    }

    /// Interpret the `FileEntry` as if it were on a ProDOS volume.
    /// The intention is that ProDOS ended up being the common denominator in many tools and formats,
    /// so this allows each file store to manage the interpretation itself.
    @Override
    public ProdosAttributes getProdosAttributes() {
        return null;
    }

    /// Retrieve non-standard components.
    @Override
    public <T> Optional<T> get(Class<T> iface) {
        return Optional.empty();
    }
}
