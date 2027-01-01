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

import org.applecommander.capability.Capability;
import org.applecommander.change.ChangeRegistry;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.Directory;
import org.applecommander.filestore.FileStore;
import org.applecommander.ui.DisplayColumn;
import org.applecommander.ui.DisplayMode;
import org.applecommander.usage.ComputedSectorUsage;
import org.applecommander.usage.ComputedSectorUsage.UsagePopulator;
import org.applecommander.usage.SectorAllocator;
import org.applecommander.usage.UsageType;
import org.applecommander.util.Container;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.InformationGroup;

import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;

public class DOSFileStore extends ChangeRegistry<FileStore.FileStoreChangeEvent> implements FileStore, DOSConstants {
    private final TrackSectorDevice device;
    private final int catalogTrack;
    private final DOSDirectory rootDirectory;
    private final ComputedSectorUsage usage;
    private final SectorAllocator allocator;
    private DataBuffer vtoc;

    DOSFileStore(TrackSectorDevice device, int catalogTrack) {
        this.device = device;
        this.catalogTrack = catalogTrack;
        this.rootDirectory = new DOSDirectory(this);
        this.usage = new ComputedSectorUsage(device.getGeometry(), this::usage);
        this.allocator = new SectorAllocator(this::getUsage, this::setUsed, device.getGeometry());
        readVTOC();
    }

    /// Read in a fresh copy of the VTOC.
    public void readVTOC() {
        this.vtoc = device.readSector(catalogTrack, 0);
        this.usage.populateUsage();
    }

    /// Write out the current copy of the VTOC.
    public void writeVTOC() {
        device.writeSector(catalogTrack, 0, vtoc);
    }

    /// Make the raw VTOC available to classes in the package.
    DataBuffer getVTOC() {
        return vtoc;
    }

    void notifyChangeListeners(ChangeType changeType) {
        switch (changeType) {
            case DATA_UPDATED, FILE_CREATED, FILE_DELETED -> readVTOC();
        }
        notifyChangeListeners(new FileStoreChangeEvent(this, changeType));
    }

    /// Common method to compute the VTOC bitmap location. Call with an application action function
    /// and return whatever makes sense (including `null` for, essentially, no return).
    public <T> T actOnVTOCBitmap(int track, int sector, BiFunction<Integer,Integer,T> actionFn) {
        final int sectorsPerTrack = vtoc.getUnsignedByte(VTOC_SECTORS_PER_TRACK);
        int bitNumber = sectorsPerTrack - sector - 1;
        int sectorOffset = bitNumber >> 3;
        int bit = 7 - (bitNumber & 0x7);
        int trackOffset = VTOC_BITMAP_BASE + (track * 4);
        int offset = trackOffset + sectorOffset;
        return actionFn.apply(offset, bit);
    }

    /// Get the usage type for the given sector.
    public UsageType getUsage(int track, int sector) {
        return actOnVTOCBitmap(track, sector, (offset, bit) -> {
            UsageType usedType = track < 3 ? UsageType.SYSTEM : UsageType.USED;
            return vtoc.isBitSet(offset,bit) ? UsageType.FREE : usedType;
        });
    }

    /// Set the used status for a sector in the sector usage bitmap.
    public void setUsed(int track, int sector, boolean used) {
        actOnVTOCBitmap(track, sector, (offset, bit) -> {
            // Free = bit on; Used = bit off
            vtoc.putBit(offset, bit, !used);
            return null;
        });
    }

    /// Compute the usage for this disk. We layer file details on top of the standard used/free indicators
    /// as well as the catalog, VTOC, boot, and system.
    public void usage(UsagePopulator populator) {
        final int tracksPerDisk = vtoc.getUnsignedByte(VTOC_TRACKS_PER_DISK);
        final int sectorsPerTrack = vtoc.getUnsignedByte(VTOC_SECTORS_PER_TRACK);
        // Mark the used/free sectors based on the VTOC contents
        for (int track=0; track<tracksPerDisk; track++) {
            for (int sector=0; sector<sectorsPerTrack; sector++) {
                populator.setUsage(track, sector, getUsage(track, sector));
            }
        }
        // Always.
        populator.setUsage(0, 0, UsageType.BOOT);
        // Follow the VTOC & catalog
        populator.setUsage(catalogTrack, 0, UsageType.BITMAP);
        DOSLinkFollower follower = new DOSLinkFollower(device);
        final int firstCatalogSector = vtoc.getUnsignedByte(NEXT_SECTOR);
        follower.follow(catalogTrack, firstCatalogSector, (t,s,_) -> {
            populator.setUsage(t, s, UsageType.DIRECTORY);
            return DOSLinkFollower.ContinuationFlag.CONTINUE;
        });
        // Chase the files.
        rootDirectory.getTypedFiles(DOSFileEntry.class).forEach(fileEntry -> {
            if (fileEntry.isDeleted()) return;
            fileEntry.getFileSectors(true).forEach(coord -> {
                if (coord.track() != 0 && device.getGeometry().isValid(coord.track(), coord.sector())) {
                    populator.setUsage(coord.track(), coord.sector(), UsageType.FILE);
                }
            });
        });
    }

    /// Get the type of file store. This is a generic name, such as "RDOS 2.1" or "ShrinkIt".
    @Override
    public String getType() {
        int releaseNumber = vtoc.getUnsignedByte(VTOC_RELEASE_NUMBER);
        int minorVersion = 3;
        if (device.getGeometry().sectorsPerTrack() == 13) {
            minorVersion = Math.clamp(releaseNumber, 0, 2);
        }
        return String.format("DOS 3.%d", minorVersion);
    }

    /// The label is a mechanism to distinguish multiple file stores in a single file.
    /// For instance, UniDOS has two file stores in the file, so it would have two
    /// different labels such as "Disk 1" and "Disk 2".
    @Override
    public String getLabel() {
        int volumeNumber = vtoc.getUnsignedByte(VTOC_VOLUME_NUMBER);
        return String.format("DISK VOLUME %d", volumeNumber);
    }

    /// All FileStores support a "root" directory that references all files.
    @Override
    public Directory getRootDirectory() {
        return rootDirectory;
    }

    /// This is the path separator character.
    @Override
    public String getPathSeparator() {
        return "";
    }

    /// Yields a list of columns to be used in this display mode.
    @Override
    public List<DisplayColumn> getDisplayColumns() {
        return DisplayColumn.builder(DOSFileEntry.class)
                .center("Locked?").yesNo(DOSFileEntry::isLocked).done()
                .center("File Type").string(DOSFileEntry::getFileType).done()
                .center("Size").integer(DOSFileEntry::getSectors, "%03d").done()
                .left("Name").string(DOSFileEntry::getName).done()
                .right("Length").integer(DOSFileEntry::getSize, "%,d").mode(DisplayMode.DETAIL).done()
                .left("T/S List").object(DOSFileEntry::getFirstTrackSectorListCoordinate)
                    .mode(DisplayMode.DETAIL).done()
                .toList();
    }

    /// Helps identify capabilities of the existing component.
    @Override
    public boolean can(Capability capability) {
        return CAPABILITIES.contains(capability);
    }

    /// Retrieve non-standard components.
    @Override
    public <T> Optional<T> get(Class<T> iface) {
        return Container.get(iface, device, usage, allocator);
    }

    /// Get information about this component.
    @Override
    public List<InformationGroup> information() {
        return InformationGroup.builder(getType())
                .item("Label").value(getLabel())
                .item("Files").value(rootDirectory.getFiles().size())
                .merge(usage)
                .get(device);
    }
}
