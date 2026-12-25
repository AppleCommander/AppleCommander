/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2026 by Robert Greene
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
package com.webcodepro.applecommander.storage.os.dos33;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.testconfig.TestConfig;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/// The DOS 3.3 volume number and the program a disk runs at boot can be read and changed.
/// Uses upstream's MASTER.DSK, read into memory (the file is not changed), and a disk made in code.
public class DosVolumeAndStartupTest {
    @Test
    public void masterDiskStartupProgramAndVolume() throws Exception {
        byte[] image = Files.readAllBytes(Path.of(TestConfig.getInstance().getDiskDir(), "MASTER.DSK"));
        DosFormatDisk disk = new DosFormatDisk("MASTER.DSK", device(image), DosFormatDisk.CATALOG_TRACK);
        assertEquals("HELLO", disk.getStartupProgram().orElseThrow());
        assertTrue(disk.getDiskInformation().stream().anyMatch(i ->
                i.getLabel().equals("Startup Program") && i.getValue().equals("HELLO")));

        disk.setStartupProgram("menu");
        assertEquals("MENU", disk.getStartupProgram().orElseThrow());
        byte[] sector = disk.readSector(1, 9);
        assertEquals((byte) ('M' | 0x80), sector[0x75]);
        assertEquals((byte) 0xa0, sector[0x75 + 29]);      // padded with spaces
        assertThrows(IllegalArgumentException.class, () -> disk.setStartupProgram(" "));

        disk.setDiskName("DISK VOLUME 200");
        assertEquals(200, disk.getVolumeNumber());
        assertEquals("DISK VOLUME #200", disk.getDiskName());
        assertThrows(IllegalArgumentException.class, () -> disk.setDiskName("255"));
        assertThrows(IllegalArgumentException.class, () -> disk.setDiskName("none"));
        assertThrows(IllegalArgumentException.class, () -> disk.setVolumeNumber(0));
    }

    @Test
    public void diskWithoutDosRunsNoProgram() {
        DosFormatDisk disk = DosFormatDisk.create("blank.dsk", device(new byte[DiskConstants.APPLE_140KB_DISK]))[0];
        assertTrue(disk.getStartupProgram().isEmpty());
        assertThrows(IllegalStateException.class, () -> disk.setStartupProgram("HELLO"));
        assertEquals(254, disk.getVolumeNumber());
        disk.setVolumeNumber(1);
        assertEquals(1, disk.getVolumeNumber());
    }

    private static OrderedTrackSectorDevice device(byte[] image) {
        return new OrderedTrackSectorDevice(
                DataBufferSource.create(image, "test").get(), SectorOrder.DOS);
    }
}
