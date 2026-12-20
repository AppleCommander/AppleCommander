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
import org.applecommander.util.Container;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.InformationGroup;

import java.util.List;
import java.util.Optional;

public class DOSFileStore extends ChangeRegistry<FileStore.FileStoreChangeEvent> implements FileStore, DOSConstants {
    private final TrackSectorDevice device;
    private final int catalogTrack;
    private final DOSDirectory rootDirectory;

    DOSFileStore(TrackSectorDevice device, int catalogTrack) {
        this.device = device;
        this.catalogTrack = catalogTrack;
        this.rootDirectory = new DOSDirectory(this);
    }

    public DataBuffer readVTOC() {
        return device.readSector(catalogTrack, 0);
    }

    /// Get the type of file store. This is a generic name, such as "RDOS 2.1" or "ShrinkIt".
    @Override
    public String getType() {
        DataBuffer vtoc = readVTOC();
        int releaseNumber = vtoc.getUnsignedByte(VTOC_RELEASE_NUMBER);
        int minorVersion = 3;
        if (device.getGeometry().sectorsPerTrack() == 13) {
            minorVersion = Math.clamp(releaseNumber, 1, 2);
        }
        return String.format("DOS 3.%d", minorVersion);
    }

    /// The label is a mechanism to distinguish multiple file stores in a single file.
    /// For instance, UniDOS has two file stores in the file, so it would have two
    /// different labels such as "Disk 1" and "Disk 2".
    @Override
    public String getLabel() {
        DataBuffer vtoc = readVTOC();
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
        return Container.get(iface, device);
    }

    /// Get information about this component.
    @Override
    public List<InformationGroup> information() {
        return InformationGroup.builder(getType())
                .item("Label").value(getLabel())
                .item("Files").value(rootDirectory.getFiles().size())
                .get(device);
    }
}
