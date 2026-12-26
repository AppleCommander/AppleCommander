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
package com.webcodepro.applecommander.storage;

import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/**
 * Disk map rulers take their plural labels from the storage bundle instead of
 * adding an English "s" to the singular.
 */
public class BitmapLabelsPluralTest {
    private static Source blank(String name) {
        return DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, name).get();
    }

    @Test
    public void prodosAndPascalCountBlocks() {
        BlockDevice prodos = new ProdosOrderedBlockDevice(blank("p.po"), BlockDevice.STANDARD_BLOCK_SIZE);
        assertArrayEquals(new String[] { "Blocks" },
                ProdosFormatDisk.create("p.po", "P", prodos)[0].getBitmapLabelsPlural());
        BlockDevice pascal = new ProdosOrderedBlockDevice(blank("q.po"), BlockDevice.STANDARD_BLOCK_SIZE);
        assertArrayEquals(new String[] { "Blocks" },
                PascalFormatDisk.create("q.po", "Q", pascal)[0].getBitmapLabelsPlural());
    }

    @Test
    public void dosCountsTracksAndSectors() {
        DosFormatDisk disk = DosFormatDisk.create("d.dsk", new OrderedTrackSectorDevice(blank("d.dsk"), SectorOrder.DOS))[0];
        assertArrayEquals(new String[] { "Tracks", "Sectors" }, disk.getBitmapLabelsPlural());
    }
}
