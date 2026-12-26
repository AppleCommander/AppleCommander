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

import org.applecommander.capability.Capability;
import org.applecommander.change.ChangeRegistry;
import org.applecommander.converter.NakedOSSymbolTable;
import org.applecommander.device.SectorOrder;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.device.TrackSectorDevice.Geometry;
import org.applecommander.filestore.FileStore;
import org.applecommander.ui.DisplayColumn;
import org.applecommander.usage.SectorBitmapUsage;
import org.applecommander.usage.UsageType;
import org.applecommander.util.Container;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.InformationGroup;

import java.util.List;
import java.util.Optional;

public class NakedOSFileStore extends ChangeRegistry<FileStore.FileStoreChangeEvent> implements FileStore, NakedOSConstants {
    private final TrackSectorDevice device;
    private final NakedOSDirectory rootDirectory;
    private final SectorBitmapUsage usage;
    private NakedOSSymbolTable symbolTable;
    private DataBuffer catalog;

    /// Open the NakedOS file store on a device already known to hold a NakedOS disk (the
    /// older `NakedosFormatDisk` uses this to rename files).
    public static NakedOSFileStore open(TrackSectorDevice device) {
        return new NakedOSFileStore(device);
    }

    NakedOSFileStore(TrackSectorDevice device) {
        this.device = device.request(SectorOrder.NIBBLE);
        this.rootDirectory = new NakedOSDirectory(this);
        this.usage = new SectorBitmapUsage(device.getGeometry(), this::getUsage);
        loadSymbolTable();
    }

    /// Figure out if we have a symbol table and set it up.
    private void loadSymbolTable() {
        this.symbolTable = this.rootDirectory.getTypedFiles(NakedOSFileEntry.class)
            .stream()
            .filter(f -> f.getFileNumber() == 3)
            .findFirst()
            .map(f -> {
                try {
                    return new NakedOSSymbolTable(f);
                } catch (RuntimeException e) {
                    return null;    // not a usable symbol table: files are DFxx
                }
            })
            .orElse(null);
    }

    /// Name file `fileNumber` in Super-Mon's symbol table (its symbol's value is $DFxx; the
    /// first such symbol is renamed, other aliases are kept), or with `null` remove every
    /// symbol for it so it lists as DFxx. Both table files are written back in place.
    void setFileSymbol(int fileNumber, String symbol) {
        if (symbolTable == null) {
            throw new UnsupportedOperationException(
                "This disk has no Super-Mon symbol table (DF03 and DF04), so its files can only be DFxx");
        }
        int value = 0xdf00 + fileNumber;
        // A refused name throws before anything is changed.
        if (symbol == null) {
            symbolTable.remove(value);
        }
        else {
            symbolTable.rename(value, symbol);
        }
        DataBuffer symtbl1 = DataBuffer.wrap(symbolTable.getSymtbl1().asBytes());
        DataBuffer symtbl2 = DataBuffer.wrap(symbolTable.getSymtbl2().asBytes());
        for (NakedOSFileEntry file : rootDirectory.getTypedFiles(NakedOSFileEntry.class)) {
            if (file.getFileNumber() == 3) file.setDataFork(symtbl1);
            if (file.getFileNumber() == 4) file.setDataFork(symtbl2);
        }
        loadSymbolTable();
    }

    public DataBuffer readCatalog() {
        if (catalog == null) {
            catalog = device.readRange(CATALOG_TRACK, CATALOG_FIRST_SECTOR, CATALOG_SECTOR_COUNT);
        }
        return catalog.slice(CATALOG_OFFSET, CATALOG_BYTES);
    }
    public void writeCatalog() {
        if (catalog != null) {
            // We need to be careful to write the FULL catalog sectors and not the slice that readCatalog returns!
            device.writeRange(CATALOG_TRACK, CATALOG_FIRST_SECTOR, catalog);
        }
    }

    void notifyChangeListeners(ChangeType changeType) {
        switch (changeType) {
            case DATA_UPDATED, FILE_CREATED, FILE_DELETED -> catalog = null;
        }
        notifyChangeListeners(new FileStoreChangeEvent(this, changeType));
    }

    /// Get the usage type for the given sector.
    public UsageType getUsage(int track, int sector) {
        if (track == 0) {
            if (sector == 0) {
                return UsageType.BOOT;
            }
            else if (sector < CATALOG_FIRST_SECTOR) {
                return UsageType.SYSTEM;
            }
            else if (sector <= CATALOG_LAST_SECTOR) {
                return UsageType.DIRECTORY;
            }
        }
        Geometry geometry = device.getGeometry();
        int offset = geometry.calculateSectorOffset(track, sector);
        return switch (readCatalog().getUnsignedByte(offset)) {
            case SECTOR_RESERVED -> UsageType.SYSTEM;
            case SECTOR_FREE -> UsageType.FREE;
            default -> UsageType.FILE;
        };
    }

    /// Get the type of file store. This is a generic name, such as "RDOS 2.1" or "ShrinkIt".
    @Override
    public String getType() {
        return "NakedOS";
    }

    /// The label is a mechanism to distinguish multiple file stores in a single file.
    /// For instance, UniDOS has two file stores in the file, so it would have two
    /// different labels such as "Disk 1" and "Disk 2".
    @Override
    public String getLabel() {
        return "NakedOS";
    }

    /// All FileStores support a "root" directory that references all files.
    @Override
    public NakedOSDirectory getRootDirectory() {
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
        return DisplayColumn.builder(NakedOSFileEntry.class)
                .left("DF##").integer(NakedOSFileEntry::getFileNumber, "DF%02X").done()
                .left("Len").integer(NakedOSFileEntry::getSectors, "L%02X").done()
                .left("Name").string(NakedOSFileEntry::getName).done()
                .right("Size").integer(NakedOSFileEntry::getSize, "%,d").done()
                .center("Address").integer(NakedOSFileEntry::getAddress, "$%04X").done()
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
        return Container.get(iface, device, usage, symbolTable);
    }

    /// Get information about this component.
    @Override
    public List<InformationGroup> information() {
        return InformationGroup.builder("NakedOS")
                .item("Label").value(getLabel())
                .item("Total Files").value(rootDirectory.getFiles().size())
                .merge(usage)
                .get(device);
    }
}
