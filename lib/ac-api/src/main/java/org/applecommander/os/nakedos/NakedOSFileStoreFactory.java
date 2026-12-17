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

import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.ConfigurationOption;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.FileStoreFactory;
import org.applecommander.filestore.FileStoreOrganization;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.applecommander.util.DataBuffer;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.applecommander.filestore.ConfigurationOption.getFlagValue;

public class NakedOSFileStoreFactory implements FileStoreFactory, NakedOSConstants {
    public static final String INCLUDE_SUPERMON_FLAG = "supermon";
    public static final String INCLUDE_SHORT_FLAG = "short";
    public static final List<FileStoreOrganization> ORGANIZATIONS = List.of(
        FileStoreOrganization.DISK_16SECTOR_DO,
        FileStoreOrganization.DISK_16SECTOR_NIB,
        FileStoreOrganization.DISK_16SECTOR_PO
    );

    /// The name of this factory. Usually the name and file extensions.
    @Override
    public String getName() {
        return "NakedOS (Super-Mon)";
    }

    /// Inspect the given `Source`, storing any results or messages in the context.
    @Override
    public void inspect(Context ctx) {
        ctx.trackSectorDevice()
                .check16Sector(device -> {
                    device = device.request(SectorOrder.NIBBLE);
                    if (check(device)) {
                        ctx.fileStores.add(new NakedOSFileStore(device));
                    }
                });
    }

    /// The supported organizations for `FileStore` creation. Note that this isn't particularly useful for archives,
    /// so there is a generic "archive" organization. For disk images, this will typically orient around the
    /// physical device including sector ordering, if applicable.
    @Override
    public List<FileStoreOrganization> getFileStoreOrganizations() {
        return ORGANIZATIONS;
    }

    /// The configuration options for `FileStore` creation. The key of the map is the id and is intended to be
    /// utilized in the CLI environment to locate and update a field.
    @Override
    public Map<String,ConfigurationOption> getConfigurationOptions() {
        return ConfigurationOption.builder()
                .flagValue(INCLUDE_SUPERMON_FLAG).prompt("Include SuperMon?").defaultValue(true).add()
                .flagValue(INCLUDE_SHORT_FLAG).prompt("Include Short?").defaultValue(false).add()
                .done();
    }

    /// Create a `FileStore` using the given configuration settings.
    @Override
    public FileStore create(FileStoreOrganization fileStoreOrganization, Map<String,ConfigurationOption> options) {
        Objects.requireNonNull(fileStoreOrganization);
        TrackSectorDevice device = fileStoreOrganization.createTrackSectorDevice().request(SectorOrder.NIBBLE);
        try (
            InputStream inputStream = NakedOSFileStoreFactory.class.getResourceAsStream("/files/nakedos-track0.bin");
            InputStream superMonDevDsk = NakedOSFileStoreFactory.class.getResourceAsStream("/files/Super-Mon-dev.dsk");
        ) {
            Objects.requireNonNull(inputStream);
            Objects.requireNonNull(superMonDevDsk);
            // This is NakedOS itself - always installed.
            byte[] track0 = inputStream.readAllBytes();
            device.writeRange(0, 0, DataBuffer.wrap(track0));
            // This is the _source image_ for Super-Mon and Short.
            byte[] superMonDevBytes = superMonDevDsk.readAllBytes();
            Source superMonSource = DataBufferSource.create(superMonDevBytes, "Super-Mon-Dev.dsk").get();
            TrackSectorDevice superMonDevice = new OrderedTrackSectorDevice(superMonSource, SectorOrder.DOS);
            NakedOSFileStore superMonFileStore = new NakedOSFileStore(superMonDevice);
            NakedOSDirectory superMonDirectory = superMonFileStore.getRootDirectory();
            // Set up our new image
            NakedOSFileStore fileStore = new NakedOSFileStore(device);
            NakedOSDirectory rootDirectory = fileStore.getRootDirectory();
            copyFile(rootDirectory, superMonDirectory, 0x03);         // FSYMTBL1
            copyFile(rootDirectory, superMonDirectory, 0x04);         // FSYMTBL2
            // Install things that were requested!
            if (getFlagValue(options, INCLUDE_SUPERMON_FLAG)) {
                copyFile(rootDirectory, superMonDirectory, 0x01);     // FHELLO
                copyFile(rootDirectory, superMonDirectory, 0x02);     // FSUPERMON
                copyFile(rootDirectory, superMonDirectory, 0x05);     // FSMONHELP
            }
            if (getFlagValue(options, INCLUDE_SHORT_FLAG)) {
                copyFile(rootDirectory, superMonDirectory, 0x06);     // FSHORTSUP
                copyFile(rootDirectory, superMonDirectory, 0x07);     // FSHRTHELP
                copyFile(rootDirectory, superMonDirectory, 0x10);     // FSHORT
            }
            // We create a *BRAND NEW* file store in this case, because the symbol table is loaded and cached
            // when it gets created.
            return new NakedOSFileStore(device);
        }
        catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public void copyFile(NakedOSDirectory targetDirectory, NakedOSDirectory sourceDirectory, int fileNumber) {
        NakedOSFileEntry sourceFile = sourceDirectory.getTypedFiles(NakedOSFileEntry.class).stream()
                .filter(entry -> entry.getFileNumber() == fileNumber)
                .findFirst().orElseThrow();
        String fileName = String.format("DF%02X", fileNumber);
        NakedOSFileEntry targetFile = targetDirectory.createFile(fileName);
        targetFile.setDataFork(sourceFile.getDataFork());
    }

    public boolean check(TrackSectorDevice device) {
        boolean good = false;
        if (device.getGeometry().sectorsPerDisk() == 560) {
            // Capture entire catalog
            DataBuffer cat = device.readRange(CATALOG_TRACK, CATALOG_FIRST_SECTOR, CATALOG_SECTOR_COUNT)
                                   .slice(CATALOG_OFFSET, CATALOG_BYTES);
            // Scan for validity
            for (int i = 0; i < CATALOG_BYTES; i++) {
                int fileId = cat.getUnsignedByte(i);
                boolean validNakedosReserved = i <= 0x0b && fileId == 0xfe;
                boolean othersNotReserved = i > 0x0b && fileId != 0xfe;
                boolean hex00invalid = fileId != 0x00;
                good = (validNakedosReserved || othersNotReserved) && hex00invalid;
                if (!good) break;
            }
        }
        return good;
    }
}
