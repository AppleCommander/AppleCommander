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
import org.applecommander.filestore.ContentType;
import org.applecommander.filestore.Directory;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.transfer.ProdosAttributes;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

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
    public void modifyEntry(Consumer<DataBuffer> consumer) {
        DataBuffer sectorData = device.readSector(catalogTrack, catalogSector);
        DataBuffer entryData = sectorData.slice(entryOffset, ENTRY_LENGTH);
        consumer.accept(entryData);
        device.writeSector(catalogTrack, catalogSector, sectorData);
        parent.getFileStore().notifyChangeListeners(FileStore.ChangeType.ATTRIBUTES_UPDATED);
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
        return readEntry().getFixedLengthString(ENTRY_FILE_NAME, ENTRY_NAME_LENGTH).trim();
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
    /// Note that in "The DOS Manual", page 130, it indicates the sector count is 2 bytes and yet
    /// that it is "MOD 256". However, in the "DOS Programmer's Manual", the sector count is noted
    /// as 1 byte (also "MOD 256") with the last byte the "terminator (0)".
    public int getSectors() {
        return readEntry().getUnsignedByte(ENTRY_SECTORS);
    }

    /// Returns the size, in bytes, of this item.
    /// It may be approximate (based off a sector count, for instance).
    @Override
    public long getSize() {
        DataBuffer firstSector = readFirstDataSector();
        return switch (getFileType()) {
            case "A", "I" -> firstSector.getUnsignedShort(0);
            case "B" -> firstSector.getUnsignedShort(2);
            default -> (long) getSectors() * TrackSectorDevice.SECTOR_SIZE;
        };
    }

    /// Returns the starting address of this file, or 0 if N/A.
    public int getAddress() {
        if ("B".equals(getFileType())) {
            DataBuffer firstSector = readFirstDataSector();
            return firstSector.getUnsignedShort(0);
        }
        return 0;
    }

    /// Read the files list of sectors.
    public List<TrackAndSectorCoordinate> getFileSectors(boolean includeTSList) {
        if (isDeleted()) {
            return Collections.emptyList();
        }
        final boolean sparseFile = "T".equalsIgnoreCase(getFileType());
        DOSLinkFollower follower = new DOSLinkFollower(device);
        TrackAndSectorCoordinate coordinate = getFirstTrackSectorListCoordinate();
        // Sanity test. This is for those disks with funky T/S entries (cracked ones for certain).
        if (!device.getGeometry().isValid(coordinate)) {
            return Collections.emptyList();
        }
        // Collect all the sectors, with special handling for possible sparse files ("T" only).
        List<TrackAndSectorCoordinate> result = new ArrayList<>();
        follower.follow(coordinate.track(), coordinate.sector(), (t,s,data) -> {
            // Sanity test. If the T/S link is an invalid coordinate, just abort before we do something stupid.
            int nextTrack = data.getUnsignedByte(NEXT_TRACK);
            int nextSector = data.getUnsignedByte(NEXT_SECTOR);
            if (!device.getGeometry().isValid(nextTrack, nextSector)) {
                return DOSLinkFollower.ContinuationFlag.FINISH;
            }
            if (includeTSList) {
                result.add(Coordinate.trackAndSector(t,s));
            }
            // Figure out how much to read. This (hopefully) accounts for the "sparse" random-access text files.
            int offset = 0x100 - 2;
            if (data.getUnsignedByte(NEXT_TRACK) != 0) {
                while (offset > TS_FIRST_PAIR && data.getUnsignedByte(offset) == 0) {
                    offset -= 2;
                }
            }
            for (int i=TS_FIRST_PAIR; i<=offset; i+=2) {
                int track = data.getUnsignedByte(i);
                if (track == 0 && !sparseFile) {
                    return DOSLinkFollower.ContinuationFlag.FINISH;
                }
                int sector = data.getUnsignedByte(i+1);
                if (sparseFile && track == 0 && sector == 0) {
                    continue;
                }
                if (!device.getGeometry().isValid(track, sector)) {
                    // We found an invalid T/S, so we quit in an abundance of caution.
                    return DOSLinkFollower.ContinuationFlag.FINISH;
                }
                result.add(Coordinate.trackAndSector(track, sector));
            }
            return DOSLinkFollower.ContinuationFlag.CONTINUE;
        });
        return result;
    }

    /// Utility method to grab the first sectors. Used by A, I, and B types.
    public DataBuffer readFirstDataSector() {
        if (isDeleted()) {
            return DataBuffer.create(TrackSectorDevice.SECTOR_SIZE);
        }
        List<TrackAndSectorCoordinate> result = new ArrayList<>();
        DOSLinkFollower follower = new DOSLinkFollower(device);
        TrackAndSectorCoordinate coordinate = getFirstTrackSectorListCoordinate();
        // Sanity test. This is for those disks with funky T/S entries (cracked ones for certain).
        if (!device.getGeometry().isValid(coordinate)) {
            return DataBuffer.create(TrackSectorDevice.SECTOR_SIZE);
        }
        follower.follow(coordinate.track(), coordinate.sector(), (t,s,data) -> {
            // Sanity test. If the T/S link is an invalid coordinate, just abort before we do something stupid.
            int nextTrack = data.getUnsignedByte(NEXT_TRACK);
            int nextSector = data.getUnsignedByte(NEXT_SECTOR);
            if (!device.getGeometry().isValid(nextTrack, nextSector)) {
                return DOSLinkFollower.ContinuationFlag.FINISH;
            }
            for (int i=TS_FIRST_PAIR; i<TrackSectorDevice.SECTOR_SIZE; i+=2) {
                int track = data.getUnsignedByte(i);
                if (track == 0) continue;
                int sector = data.getUnsignedByte(i+1);
                if (device.getGeometry().isValid(track, sector)) {
                    result.add(Coordinate.trackAndSector(track, sector));
                }
                return DOSLinkFollower.ContinuationFlag.FINISH;
            }
            return DOSLinkFollower.ContinuationFlag.CONTINUE;
        });
        if (result.isEmpty()) {
            return DataBuffer.create(TrackSectorDevice.SECTOR_SIZE);
        }
        int track = result.getFirst().track();
        int sector = result.getFirst().sector();
        return device.readSector(track, sector);
    }

    /// Return the file's data.
    /// This does not include any metadata that may be embedded with the file.
    @Override
    public DataBuffer getDataFork() {
        if (isDeleted()) {
            return DataBuffer.create(0);
        }
        DataBuffer data = device.readList(getFileSectors(false));
        switch (getFileType()) {
            case "A", "I" -> {
                if (data.limit() >= 2) {
                    int length = Math.min(data.getUnsignedShort(0), data.limit() - 2);
                    data = data.slice(2, length);
                }
            }
            case "B" -> {
                if (data.limit() >= 4) {
                    int length = Math.min(data.getUnsignedShort(2), data.limit()-4);
                    data = data.slice(4, length);
                }
            }
            default -> {}
        }
        return data;
    }

    /// Interpret the `FileEntry` as if it were on a ProDOS volume.
    /// The intention is that ProDOS ended up being the common denominator in many tools and formats,
    /// so this allows each file store to manage the interpretation itself.
    @Override
    public ProdosAttributes getProdosAttributes() {
        ProdosAttributes.Builder builder = ProdosAttributes.builder()
                .name(getName())
                .unlocked()
                .size(getSize());
        switch (getFileType()) {
            case "A" -> builder.BAS(0x801);
            case "I" -> builder.INT();
            case "B" -> builder.BIN(getAddress());
            case "T" -> builder.TXT();
        }
        return builder.get();
    }

    /// Return the type of content, if known. It should never return null; use UNKNOWN if not known.
    ///
    /// @see ContentType
    @Override
    public ContentType getContentType() {
        final String name = getName();
        final DataBuffer firstSector = readFirstDataSector();
        return switch (getFileType()) {
            case "A" -> ContentType.APPLESOFT;
            case "I" -> ContentType.INTEGER_BASIC;
            case "B" -> {
                final int firstByte = firstSector.getUnsignedByte(4);
                final int secondByte = firstSector.getUnsignedByte(5);
                final int thirdASCII = firstSector.getUnsignedByte(6) & 0x7f;
                if (name.startsWith("S:") && (firstByte == 0xdd || secondByte == 0xdd)) {
                    // RobotWar _mostly_ starts with "]" high byte, sometimes a space and then "]".
                    yield ContentType.ROBOTWAR_SOURCE;
                }
                else if (name.endsWith(".S")) {
                    yield ContentType.MERLIN_SOURCE;
                }
                else if (name.endsWith(".SHK") || name.endsWith(".SDK")) {
                    yield ContentType.ARCHIVE_IMAGE;
                }
                else if (name.endsWith(".MW") && firstByte == 0x8d && thirdASCII >= 0x20) {
                    // MagicWindow "formatted" documents (type "B") have $8D at beginning and end of first 256 bytes
                    // (not in first sector, unfortunately).  But, the 2nd byte seems to indicate header/footer and the
                    // 3rd byte has the text of the header/footer.
                    yield ContentType.MAGIC_WINDOW_FORMATTED_DOCUMENT;
                }
                yield ContentType.BINARY;
            }
            case "T" -> {
                if (name.startsWith("T.")) {
                    yield ContentType.MERLIN_SOURCE;
                }
                else {
                    yield ContentType.HIGH_ASCII;
                }
            }
            default -> ContentType.UNKNOWN;
        };
    }
}
