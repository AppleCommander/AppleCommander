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
import org.applecommander.device.Coordinate;
import org.applecommander.device.Coordinate.TrackAndSectorCoordinate;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.device.TrackSectorDevice.Geometry;
import org.applecommander.filestore.ContentType;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.WritableFileEntry;
import org.applecommander.transfer.ProdosAttributes;
import org.applecommander.usage.SectorAllocator;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class NakedOSFileEntry implements WritableFileEntry, NakedOSConstants {
    private final NakedOSDirectory directory;
    private final TrackSectorDevice device;
    private final int fileNumber;

    NakedOSFileEntry(NakedOSDirectory directory, int fileNumber) {
        this.directory = directory;
        this.device = directory.getFileStore().get(TrackSectorDevice.class).orElseThrow();
        this.fileNumber = fileNumber;
    }

    public List<TrackAndSectorCoordinate> getFileSectors() {
        DataBuffer catalog = directory.getFileStore().readCatalog();
        Geometry geometry = device.getGeometry();
        int offset = 0;
        List<TrackAndSectorCoordinate> sectors = new ArrayList<>();
        for (int t=0; t<geometry.tracksOnDisk(); t++) {
            for (int s=0; s<geometry.sectorsPerTrack(); s++) {
                if (catalog.getUnsignedByte(offset) == fileNumber) {
                    sectors.add(Coordinate.trackAndSector(t, s));
                }
                offset++;
            }
        }
        return sectors;
    }

    public void setUsage(int track, int sector, boolean used) {
        DataBuffer catalog = getFileStore().readCatalog();
        int index = device.getGeometry().calculateSectorOffset(track, sector);
        catalog.putByte(index, used ? fileNumber : SECTOR_FREE);
    }

    /// The `Directory` that holds this file.
    @Override
    public NakedOSDirectory getParent() {
        return directory;
    }

    /// Indicates if this `FileEntry` is deleted.
    @Override
    public boolean isDeleted() {
        return false;
    }

    /// Returns the `FileStore` that this `Entry` originates from.
    @Override
    public NakedOSFileStore getFileStore() {
        return directory.getFileStore();
    }

    public int getFileNumber() {
        return fileNumber;
    }

    /// Returns the name of this entry: either a directory name or a file name.
    /// This does not contain any directory components -- strictly the name of this entry.
    /// Note that depending on context, this may be a computed field.
    @Override
    public String getName() {
        return getFileStore().get(NakedOSSymbolTable.class)
            .flatMap(st -> st.findEntry(0xdf00 + getFileNumber()))
            .map(NakedOSSymbolTable.Entry::getSymbol)
            .orElse(String.format("DF%02X", fileNumber));
    }

    public int getSectors() {
        return getFileSectors().size();
    }

    /// Returns the size, in bytes, of this item.
    /// It may be approximate (based off a sector count, for instance).
    @Override
    public long getSize() {
        return (long) getFileSectors().size() * TrackSectorDevice.SECTOR_SIZE;
    }

    public int getAddress() {
        if (fileNumber == 0x01) {
            // Boot program is at $1800
            return 0x1800;
        }
        else {
            // This is the default code area.
            return 0x6000;
        }
    }

    /// Return the file's data.
    /// This does not include any metadata that may be embedded with the file.
    @Override
    public DataBuffer getDataFork() {
        return device.readList(getFileSectors());
    }

    /// Interpret the `FileEntry` as if it were on a ProDOS volume.
    /// The intention is that ProDOS ended up being the common denominator in many tools and formats,
    /// so this allows each file store to manage the interpretation itself.
    @Override
    public ProdosAttributes getProdosAttributes() {
        return ProdosAttributes.builder()
                .size(getSize())
                .BIN(getAddress())
                .unlocked()
                .name(getName())
                .dataFork(getDataFork())
                .get();
    }

    /// Retrieve non-standard components.
    @Override
    public <T> Optional<T> get(Class<T> iface) {
        return Optional.empty();
    }

    /// Return the type of content, if known. It should never return null; use UNKNOWN if not known.
    @Override
    public ContentType getContentType() {
        return switch(fileNumber) {
            // Boot program is DF01 (FHELLO), address is $1800.
            case 0x01 -> ContentType.BINARY_65C02;
            // These are the symbol table files"FSYMTBL1" and "FSYMTBL2".
            case 0x03,0x04 -> ContentType.NAKEDOS_SYMBOL_TABLE;
            // Anything else is unknown but likely an application.
            default -> ContentType.BINARY;
        };
    }

    /// Allows the name of this entry to be changed.
    @Override
    public void setName(String name) {
        // NakedOS has no names in its catalog: a file is DFxx, or the symbol Super-Mon's
        // symbol table gives its address $DFxx. A new name is written to that table; this
        // file's own DFxx name removes its symbol. Another file's DFxx name cannot be taken.
        if (name == null || name.equalsIgnoreCase(getName())) {
            return;
        }
        Optional<Integer> number = fileNumberOf(name);
        if (number.isPresent()) {
            if (number.get() != fileNumber) {
                throw new UnsupportedOperationException(String.format(
                    "%s names file DF%02X; NakedOS cannot renumber a file, so this one stays %s",
                    name.toUpperCase(), number.get(), getName()));
            }
            getFileStore().setFileSymbol(fileNumber, null);
            return;
        }
        getFileStore().setFileSymbol(fileNumber, name);
    }

    /// The file number in a name of the form DFxx (xx hexadecimal, 01 to FD), if it is one.
    public static Optional<Integer> fileNumberOf(String name) {
        if (name == null || !name.toUpperCase().matches("DF[0-9A-F]{2}")) return Optional.empty();
        int number = Integer.parseInt(name.substring(2), 16);
        return (number >= 0x01 && number < 0xfe) ? Optional.of(number) : Optional.empty();
    }

    /// Store the file's data.
    /// This does not include any metadata that may be embedded with the file.
    @Override
    public void setDataFork(DataBuffer data) {
        List<TrackAndSectorCoordinate> currentSectors = getFileSectors();
        // Due to the fact that "allocation" requires the file number, we cannot share the SectorAllocator.
        SectorAllocator allocator = new SectorAllocator(getFileStore()::getUsage, this::setUsage, device.getGeometry());
        int requiredSectors = device.calculateRequiredSectors(data.limit());
        List<TrackAndSectorCoordinate> sectors = allocator.allocateSectors(requiredSectors, currentSectors);
        device.writeList(sectors, data);
        getFileStore().writeCatalog();
        getFileStore().notifyChangeListeners(FileStore.ChangeType.DATA_UPDATED);
    }
}
