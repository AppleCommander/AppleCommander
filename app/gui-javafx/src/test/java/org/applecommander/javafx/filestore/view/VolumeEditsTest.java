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
package org.applecommander.javafx.filestore.view;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/// Volume renames from the Information view, on disks made in code.
public class VolumeEditsTest {
    @Test
    public void prodosVolumeIsRenamedWithAValidName() throws Exception {
        ProdosFormatDisk disk = ProdosFormatDisk.create("v.po", "OLD.NAME",
                new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "v").get(),
                        BlockDevice.STANDARD_BLOCK_SIZE))[0];
        assertTrue(VolumeEdits.canRenameVolume(disk));
        assertEquals("OLD.NAME", VolumeEdits.currentName(disk));
        VolumeEdits.renameVolume(disk, "my disk 2");
        assertEquals("MY.DISK.2", VolumeEdits.currentName(disk));
        assertThrows(IllegalArgumentException.class, () -> VolumeEdits.renameVolume(disk, " "));
        assertTrue(VolumeEdits.startupProgram(disk).isEmpty());
    }

    @Test
    public void dosVolumeTakesANumber() {
        DosFormatDisk disk = DosFormatDisk.create("v.dsk", new OrderedTrackSectorDevice(
                DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "v").get(), SectorOrder.DOS))[0];
        assertTrue(VolumeEdits.canRenameVolume(disk));
        assertEquals("254", VolumeEdits.currentName(disk));
        VolumeEdits.renameVolume(disk, "17");
        assertEquals("17", VolumeEdits.currentName(disk));
        assertThrows(IllegalArgumentException.class, () -> VolumeEdits.renameVolume(disk, "300"));
        assertTrue(VolumeEdits.startupProgram(disk).isEmpty());     // no DOS on a blank disk
    }
}
