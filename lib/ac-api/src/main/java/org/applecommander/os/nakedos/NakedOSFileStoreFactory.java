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

import org.applecommander.device.SectorOrder;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.FileStoreFactory;
import org.applecommander.util.DataBuffer;

public class NakedOSFileStoreFactory implements FileStoreFactory, NakedOSConstants {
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
