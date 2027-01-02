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
package com.webcodepro.applecommander.storage.os.rdos;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.device.TrackSectorToBlockAdapter;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.FileStoreOrganization;
import org.applecommander.filestore.FileStores;
import org.applecommander.os.rdos.RDOSFileStore;
import org.applecommander.os.rdos.RDOSFileStoreFactory;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// The SWT New Disk wizard made RDOS disks with the older formatter, which writes a placeholder
/// catalog routine that RDOS refuses. `createRdos33` writes the RDOS 3.3 disk the newer RDOS
/// support builds from its template.
public class RdosCreateRdos33Test {
    @Test
    public void newDiskIsRecognizedAsRdos33WithItsStartupFile() {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new.dsk").get();
        RdosFormatDisk[] disks = RdosFormatDisk.createRdos33("new.dsk",
                new OrderedTrackSectorDevice(source, SectorOrder.DOS));
        assertEquals(1, disks.length);

        List<FileStore> stores = FileStores.inspect(source).fileStores;
        RDOSFileStore rdos = stores.stream().filter(RDOSFileStore.class::isInstance)
                .map(RDOSFileStore.class::cast).findFirst().orElseThrow();
        assertTrue(rdos.getRootDirectory().findFile("SYSTEMBOOT").isPresent());
    }

    @Test
    public void newDiskMatchesTheTemplateDiskByteForByte() {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new.dsk").get();
        RdosFormatDisk.createRdos33("new.dsk", new OrderedTrackSectorDevice(source, SectorOrder.DOS));
        RDOSFileStore template = FileStores.get(RDOSFileStoreFactory.class)
                .create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        assertArrayEquals(template.get(Source.class).orElseThrow().readAllBytes().asBytes(),
                source.readAllBytes().asBytes());
    }

    @Test
    public void olderDiskViewListsTheSameFiles() {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new.dsk").get();
        RdosFormatDisk disk = RdosFormatDisk.createRdos33("new.dsk",
                new OrderedTrackSectorDevice(source, SectorOrder.DOS))[0];
        List<String> names = disk.getFiles().stream().filter(f -> !f.isDeleted())
                .map(FileEntry::getFilename).toList();
        assertTrue(names.contains("SYSTEMBOOT"), names.toString());
    }

    /// What the wizard used to make: AppleCommander's newer RDOS support does not find RDOS on it,
    /// because the catalog code block RDOS runs for its catalog is a placeholder.
    @Test
    public void olderFormatterDiskIsNotRdos() {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "old.dsk").get();
        TrackSectorDevice device = new OrderedTrackSectorDevice(source, SectorOrder.DOS);
        BlockDevice blocks = new TrackSectorToBlockAdapter(device, TrackSectorToBlockAdapter.BlockStyle.RDOS);
        RdosFormatDisk.create("old.dsk", blocks);
        assertFalse(FileStores.inspect(source).fileStores.stream().anyMatch(RDOSFileStore.class::isInstance));
    }
}
