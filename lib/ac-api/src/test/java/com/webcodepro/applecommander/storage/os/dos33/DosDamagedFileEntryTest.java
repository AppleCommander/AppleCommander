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
package com.webcodepro.applecommander.storage.os.dos33;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskFullException;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Catalog entries on damaged or nonstandard DOS disks (cracks, hidden catalogs) can hold any
 * bytes. Reading, sizing, or deleting such an entry must not throw an Error, read off the
 * disk, build a file far larger than the disk, or loop forever. See issue #138.
 */
public class DosDamagedFileEntryTest {
    private DosFormatDisk disk;

    @BeforeEach
    public void newDisk() {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "damaged").get();
        TrackSectorDevice device = new OrderedTrackSectorDevice(source, SectorOrder.DOS);
        disk = DosFormatDisk.create("damaged.dsk", device)[0];
    }

    @Test
    public void listOffTheDiskReadsAsEmpty() throws DiskFullException {
        DosFileEntry entry = file("OFF", 600);
        entry.setTrack(35);     // a 35-track disk has tracks 0 to 34
        entry.setSector(0);

        assertEquals(0, entry.getFileData().length);
        assertDoesNotThrow(entry::getSize);
    }

    @Test
    public void sectorOffTheTrackReadsAsEmpty() throws DiskFullException {
        DosFileEntry entry = file("SECTOR", 600);
        entry.setSector(16);    // a 16-sector track has sectors 0 to 15

        assertEquals(0, entry.getFileData().length);
    }

    @Test
    public void dataSectorOffTheDiskEndsTheFile() throws DiskFullException {
        DosFileEntry entry = file("DATA", 3 * 256);
        byte[] list = disk.readSector(entry.getTrack(), entry.getSector());
        list[0x0e] = 40;        // second data sector: track 40
        disk.writeSector(entry.getTrack(), entry.getSector(), list);

        assertEquals(256, disk.getFileData(entry).length);
        assertEquals(252, entry.getFileData().length);  // the header claims 768 bytes; 252 are there
    }

    @Test
    public void bogusSectorCountIsNotTheFileSize() throws DiskFullException {
        DosFileEntry entry = file("COUNT", 600);    // 4-byte header + 600 bytes: 3 data sectors
        entry.setSectorsUsed(0x7fff);

        assertEquals(3 * 256, disk.getFileData(entry).length);
        assertEquals(600, entry.getFileData().length);
    }

    @Test
    public void listThatLinksToItselfIsReadOnce() throws DiskFullException {
        DosFileEntry entry = file("LOOP", 600);
        entry.setSectorsUsed(0x7fff);
        byte[] list = disk.readSector(entry.getTrack(), entry.getSector());
        list[0x01] = (byte) entry.getTrack();
        list[0x02] = (byte) entry.getSector();
        disk.writeSector(entry.getTrack(), entry.getSector(), list);

        assertEquals(3 * 256, disk.getFileData(entry).length);
        assertEquals(600, entry.getFileData().length);
    }

    @Test
    public void deletingListThatLinksToItselfFinishes() throws DiskFullException {
        DosFileEntry entry = file("LOOP", 600);
        byte[] list = disk.readSector(entry.getTrack(), entry.getSector());
        list[0x01] = (byte) entry.getTrack();
        list[0x02] = (byte) entry.getSector();
        disk.writeSector(entry.getTrack(), entry.getSector(), list);
        int freeBefore = disk.getFreeSectors();

        assertTimeoutPreemptively(Duration.ofSeconds(5), entry::delete);
        assertEquals(freeBefore + 4, disk.getFreeSectors());
    }

    @Test
    public void deletingListThatPointsOffTheDiskFinishes() throws DiskFullException {
        DosFileEntry entry = file("OFF", 600);
        byte[] list = disk.readSector(entry.getTrack(), entry.getSector());
        list[0x01] = 40;        // next list: track 40
        list[0x0e] = 40;        // second data sector: track 40
        disk.writeSector(entry.getTrack(), entry.getSector(), list);
        int freeBefore = disk.getFreeSectors();

        assertTimeoutPreemptively(Duration.ofSeconds(5), entry::delete);
        assertEquals(freeBefore + 3, disk.getFreeSectors());   // the list and the two good data sectors
    }

    /**
     * Good files read back their data sectors. A file with more than one track/sector list used to
     * come back with one extra zero-filled sector for each list after the first.
     */
    @Test
    public void goodFilesReadTheirDataSectors() throws DiskFullException {
        DosFileEntry small = file("SMALL", 600);
        DosFileEntry large = file("LARGE", 40000);

        byte[] smallData = disk.getFileData(small);
        assertEquals(3 * 256, smallData.length);
        assertEquals(600, small.getSize());
        byte[] largeData = disk.getFileData(large);
        assertEquals(157 * 256, largeData.length);  // (40000 + 4) / 256, rounded up; two lists
        assertEquals(40000, large.getSize());
        byte[] expected = new byte[40000];
        Arrays.fill(expected, (byte) 0xaa);
        assertArrayEquals(expected, Arrays.copyOfRange(largeData, 4, 40004));
    }

    private DosFileEntry file(String name, int length) throws DiskFullException {
        byte[] data = new byte[length];
        Arrays.fill(data, (byte) 0xaa);
        DosFileEntry entry = disk.createFile();
        entry.setFilename(name);
        entry.setFiletype("B");
        entry.setAddress(0x2000);
        entry.setFileData(data);
        return entry;
    }
}
