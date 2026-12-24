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

import org.applecommander.device.BlockToTrackSectorAdapter;
import org.applecommander.device.SectorOrder;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.FileStoreFactory;
import org.applecommander.util.DataBuffer;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.applecommander.os.dos.DOSLinkFollower.ContinuationFlag;

public class DOSFileStoreFactory implements FileStoreFactory, DOSConstants {
    /// The name of this factory. Usually the name and file extensions.
    @Override
    public String getName() {
        return "DOS";
    }

    /// Inspect the given `Source`, storing any results or messages in the context.
    @Override
    public void inspect(Context ctx) {
        // Traditional DOS on 13- or 16- sector floppy disks.
        ctx.trackSectorDevice()
                .check13Sector(device -> {
                    device = device.request(SectorOrder.NIBBLE);
                    int catalogTrack = check(device);
                    if (catalogTrack != -1) {
                        ctx.fileStores.add(new DOSFileStore(device, catalogTrack));
                    }
                })
                .check16Sector(device -> {
                    device = device.request(SectorOrder.DOS);
                    int catalogTrack = check(device);
                    if (catalogTrack != -1) {
                        ctx.fileStores.add(new DOSFileStore(device, catalogTrack));
                    }
                });
        // Not-so-traditional DOS on an 800K 3.5" disk.
        ctx.blockDevice()
                .check800k(blockDevice -> {
                    // These are UniDOS or OzDOS, so are expected to be mostly standard DOS type structures.
                    List.of(
                        new BlockToTrackSectorAdapter(blockDevice, UnidosAdapterStrategy.UNIDOS_DISK_1),
                        new BlockToTrackSectorAdapter(blockDevice, UnidosAdapterStrategy.UNIDOS_DISK_2),
                        new BlockToTrackSectorAdapter(blockDevice, OzdosAdapterStrategy.OZDOS_DISK_1),
                        new BlockToTrackSectorAdapter(blockDevice, OzdosAdapterStrategy.OZDOS_DISK_2)
                    ).forEach(adapter -> {
                        TrackSectorDevice device = adapter.request(SectorOrder.DOS);
                        if (checkVTOC(device, STANDARD_CATALOG_TRACK)) {
                            ctx.fileStores.add(new DOSFileStore(device, STANDARD_CATALOG_TRACK));
                        }
                    });
                });
    }

    public int check(TrackSectorDevice device) {
        for (int track = 3; track < device.getGeometry().tracksOnDisk(); track++) {
            try {
                if (checkVTOC(device, track)) {
                    return track;
                }
            } catch (Throwable t) {
                // We ignore errors. This is really only expected for nibble-type images where the
                // sector markers are whacked. (There is a DOS 3.1 master out there with tracks 3-16
                // having the markers messed up.)
            }
        }
        return -1;
    }

    public boolean checkVTOC(TrackSectorDevice device, final int catalogTrack) {
        DataBuffer vtoc = device.readSector(catalogTrack, STANDARD_VTOC_SECTOR);
        int nextTrack = vtoc.getUnsignedByte(0x01);
        int nextSector = vtoc.getUnsignedByte(0x02);
        int tracksPerDisk = vtoc.getUnsignedByte(0x34);
        int sectorsPerTrack = vtoc.getUnsignedByte(0x35);
        if (nextSector == 0 && nextTrack != 0) {
            // Some folks "hid" the catalog by setting the pointer to T17,S0 - try and adjust
            nextSector = sectorsPerTrack - 1;
        }
        if (nextSector != 0 && nextTrack == 0) {
            // Some folks zeroed out the next track field, so try the same as VTOC (T17)
            nextTrack = catalogTrack;
        }
        // Start with VTOC test
        boolean good = nextTrack <= tracksPerDisk   // expect catalog to be sensible
                && nextSector > 0                   // expect catalog to be...
                && nextSector < sectorsPerTrack     // ... a legitimate sector
                && tracksPerDisk >= catalogTrack    // expect sensible...
                && tracksPerDisk <= 50              // ... tracks per disk
                && sectorsPerTrack > 10             // expect sensible...
                && sectorsPerTrack <= 32;           // ... sectors per disk
        if (!good) return false;
        return checkCatalog(device, nextTrack, nextSector);
    }

    // Scan the catalog
    public boolean checkCatalog(TrackSectorDevice device, final int firstTrack, final int firstSector) {
        // Scan for links and check the ordering. We allow for a bit of leeway since people messed with these. Ugh.
        // Grand assumption for sector ordering: Next sector is current sector - 1:
        if (firstTrack == STANDARD_CATALOG_TRACK) {
            int likely = 0;
            int correct = 0;
            for (int i=1; i<=firstSector; i++) {
                DataBuffer data = device.readSector(firstTrack, i);
                int nextTrack = data.getUnsignedByte(NEXT_TRACK);
                int nextSector = data.getUnsignedByte(NEXT_SECTOR);
                if (nextTrack == firstTrack) {
                    likely++;
                    if (nextSector == i-1) correct++;
                }
            }
            if (correct < likely/2) {
                return false;
            }
        }
        //
        AtomicInteger errorCount = new AtomicInteger();
        DOSLinkFollower follower = new DOSLinkFollower(device);
        follower.follow(firstTrack, firstSector, (t,s,data) -> {
            data.position(CATALOG_FIRST_ENTRY);
            while (data.hasRemaining()) {
                DataBuffer entry = data.readBuffer(ENTRY_LENGTH);
                int tsTrack = entry.getUnsignedByte(ENTRY_TS_TRACK);
                int tsSector = entry.getUnsignedByte(ENTRY_TS_SECTOR);
                if (tsTrack == 0) {
                    // We're done. DOS does not read past this point, so it's pointless to continue looking for
                    // a file.
                    return ContinuationFlag.FINISH;
                }
                // Skip deleted files
                if (tsTrack == 0xff) {
                    continue;
                }
                // Do some limited testing of the file name. "Good" is high bit set, but full expect someone clever
                // used inverse characters. We skip the 1st character because clever people do use zero. Ugh.
                for (int i=1; i<ENTRY_NAME_LENGTH; i++) {
                    int ch = entry.getUnsignedByte(ENTRY_FILE_NAME+i);
                    if (ch == 0) {
                        errorCount.incrementAndGet();
                        return ContinuationFlag.FINISH;
                    }
                }
                // Allow potentially bad T/S if the file size is 0.
                int sectorSize = entry.getUnsignedShort(ENTRY_SECTORS);
                if (sectorSize == 0) continue;
                // Otherwise expect things to be legit.
                if (!device.getGeometry().isValid(tsTrack, tsSector)) {
                    errorCount.incrementAndGet();
                    return ContinuationFlag.FINISH;
                }
            }
            return ContinuationFlag.CONTINUE;
        });
        return errorCount.get() == 0;
    }
}
