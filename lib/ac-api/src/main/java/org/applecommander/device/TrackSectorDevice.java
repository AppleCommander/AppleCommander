/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2025 by Robert Greene and others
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
package org.applecommander.device;

import org.applecommander.device.Coordinate.TrackAndSectorCoordinate;
import org.applecommander.exception.UnableToWriteException;
import org.applecommander.hint.Hint;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.InformationGroup;
import org.applecommander.util.InformationProvider;
import org.applecommander.util.TriIntConsumer;

import java.util.List;

/// A `TrackSectorDevice` is any type of device that supports track and sector
/// geometry. Most of the time, this is a physical 5.25" floppy, but that can
/// be virtualized through various mechanisms, such as UniDOS.
///
/// Note that the read and write take logical sectors, and the device handles
/// the translation (skewing) into physical sectors.
public interface TrackSectorDevice extends Device {
    int SECTOR_SIZE = 256;

    /// Get information that describes the disk geometry.
    Geometry getGeometry();

    /// Get the sector order.
    SectorOrder getSectorOrder();

    /// Request a track/sector device with the given sector ordering.
    /// If the current device already supports the requested order, the same device will be returned.
    /// Otherwise, the correct skew will be identified and a wrapper device will be returned.
    default TrackSectorDevice request(SectorOrder sectorOrder) {
        if (getSectorOrder() == sectorOrder) {
            return this;
        }
        return new SkewedTrackSectorDevice(this, sectorOrder);
    }

    @Override
    default boolean is(Hint hint) {
        return switch (hint) {
            case NIBBLE_SECTOR_ORDER -> getSectorOrder() == SectorOrder.NIBBLE;
            case DOS_SECTOR_ORDER -> getSectorOrder() == SectorOrder.DOS;
            case PRODOS_BLOCK_ORDER -> getSectorOrder() == SectorOrder.PRODOS;
            default -> false;
        };
    }

    /// Read a single sector from the disk.
    default DataBuffer readSector(int track, int sector) {
        DataBuffer data = DataBuffer.create(SECTOR_SIZE);
        readSector(track, sector, 0, data);
        return data;
    }

    /// Read a single sector from the disk into the given `DataBuffer` at the given offset.
    void readSector(int track, int sector, int offset, DataBuffer data);

    /// Read a range of sectors.
    default DataBuffer readRange(int track, int sector, int totalSectors) {
        DataBuffer rangeData = DataBuffer.create(totalSectors * SECTOR_SIZE);
        performRange(track, sector, totalSectors, (t,s,o) -> readSector(t,s,o,rangeData));
        return rangeData;
    }

    /// Read data from the given list of sectors.
    default DataBuffer readList(List<TrackAndSectorCoordinate> sectorList) {
        DataBuffer listData = DataBuffer.create(sectorList.size() * SECTOR_SIZE);
        int offset = 0;
        for (TrackAndSectorCoordinate coordinate : sectorList) {
            readSector(coordinate.track(), coordinate.sector(), offset, listData);
            offset += SECTOR_SIZE;
        }
        return listData;
    }

    /// Write a single sector to the disk.
    void writeSector(int track, int sector, DataBuffer data);

    /// Write a range of sectors to the disk. Note that the data buffer is
    /// modified to be a multiple of sector size.
    default void writeRange(int track, int sector, DataBuffer data) {
        int totalSectors = calculateRequiredSectors(data.limit());
        DataBuffer newBuffer = sizeBuffer(data);
        performRange(track, sector, totalSectors, (t,s,o) -> {
            writeSector(t, s, newBuffer.slice(o, SECTOR_SIZE));
        });
    }

    /// Write data to the given list of sectors. A size check is performed and an error is raised
    /// if the sector list does not match the data size.
    default void writeList(List<TrackAndSectorCoordinate> sectorList, DataBuffer data) {
        int expectedSectors = calculateRequiredSectors(data.limit());
        if (sectorList.size() != expectedSectors) {
            throw new UnableToWriteException("sector list size (%d) does not match data size(%d)",
                    sectorList.size(), expectedSectors);
        }
        int offset = 0;
        DataBuffer newBuffer = sizeBuffer(data);
        for (TrackAndSectorCoordinate coordinate : sectorList) {
            writeSector(coordinate.track(), coordinate.sector(), newBuffer.slice(offset, SECTOR_SIZE));
            offset += SECTOR_SIZE;
        }
    }

    /// A utility method that performs an operation across a range of sectors. Mostly reusable code for the
    /// `readRange` and `writeRange` operations.
    default void performRange(int track, int sector, int totalSectors, TriIntConsumer actionFn) {
        int offset = 0;
        while (totalSectors > 0) {
            actionFn.accept(track, sector, offset);
            totalSectors--;
            offset += SECTOR_SIZE;
            sector++;
            if (sector >= getGeometry().sectorsPerTrack()) {
                sector = 0;
                track++;
            }
        }
    }

    /// Size the given `DataBuffer` to be a multiple of the sector size.
    default DataBuffer sizeBuffer(DataBuffer dataBuffer) {
        int totalSectors = calculateRequiredSectors(dataBuffer.limit());
        if (dataBuffer.limit() < totalSectors * SECTOR_SIZE) {
            DataBuffer newDataBuffer = DataBuffer.create(totalSectors * SECTOR_SIZE);
            newDataBuffer.put(0, dataBuffer);
            return newDataBuffer;
        }
        return dataBuffer;
    }

    /// A handy/common function to calculate the number of sectors needed for the given size.
    default int calculateRequiredSectors(int size) {
        return (size + SECTOR_SIZE - 1) / SECTOR_SIZE;
    }

    /// Format a disk. For most disks, this is simply a wipe to all zeros. If this
    /// disk has extended format (such as nibble formats), this is the opportunity
    /// to write out that format.
    ///
    /// NOTE: Adapter type devices have to be cautious about what device is responsible
    /// about formatting. For example, a UniDOS disk is 2x400K volumes on an 800K
    /// block device -- if they defer formatting to the 800K block device, a format on
    /// one volume also wipes out the other (in this case, do not defer to the "parent").
    /// However, if the block adapter contains a nibble-based `TrackSectorDevice`, the
    /// actual formatting needs to get to the nibble device so it can lay down sector
    /// markers and the rest of the track structure.
    default void format() {
        DataBuffer sectorData = DataBuffer.create(SECTOR_SIZE);
        for (int track = 0; track < getGeometry().tracksOnDisk(); track++) {
            for (int sector = 0; sector < getGeometry().sectorsPerTrack(); sector++) {
                writeSector(track, sector, sectorData);
            }
        }
    }

    record Geometry(int tracksOnDisk, int sectorsPerTrack) implements InformationProvider {
        public int sectorsPerDisk() {
            return tracksOnDisk*sectorsPerTrack;
        }
        public int deviceSize() {
            return sectorsPerDisk() * SECTOR_SIZE;
        }
        public int calculateSectorOffset(int track, int sector) {
            return track * sectorsPerTrack + sector;
        }
        public TrackAndSectorCoordinate sectorOffsetToCoordinate(int sectorOffset) {
            return new TrackAndSectorCoordinate(sectorOffset / sectorsPerTrack, sectorOffset % sectorsPerTrack);
        }
        public boolean isValid(TrackAndSectorCoordinate coordinate) {
            return isValid(coordinate.track(), coordinate.sector());
        }
        public boolean isValid(int track, int sector) {
            return track >= 0 && track < tracksOnDisk && sector >= 0 && sector < sectorsPerTrack;
        }

        @Override
        public List<InformationGroup> information() {
            return InformationGroup.builder("Geometry")
                .item("Type").value("Track/Sector")
                .item("Tracks on Disk").value(tracksOnDisk())
                .item("Sectors per Track").value(sectorsPerTrack())
                .item("Sectors per Disk").value(sectorsPerDisk())
                .item("Total Size (Bytes)").value("%,d", deviceSize())
                .item("Total Size (KiB)").value("%1.1f", deviceSize()/1024f)
                .get();
        }
    }
}
