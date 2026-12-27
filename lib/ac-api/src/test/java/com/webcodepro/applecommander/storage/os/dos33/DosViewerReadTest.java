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
import com.webcodepro.applecommander.storage.filters.BinaryFileFilter;
import com.webcodepro.applecommander.storage.filters.GraphicsFileFilter;
import com.webcodepro.applecommander.util.AppleUtil;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises the DOS file reads and filter choice behind View. */
public class DosViewerReadTest {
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
    public void shortBinaryUsesBinaryViewerEvenWithAGraphicsLengthInItsHeader() throws DiskFullException {
        DosFileEntry entry = file("SHORT", 600);
        byte[] raw = disk.getFileData(entry);
        AppleUtil.setWordValue(raw, 2, 8192);
        disk.setFileData(entry, raw);

        assertEquals(8192, entry.getSize());
        assertEquals(raw.length - 4, entry.getFileData().length);
        assertInstanceOf(BinaryFileFilter.class, entry.getSuggestedFilter());
    }

    @Test
    public void readableGraphicsSizesUseGraphicsViewer() throws DiskFullException {
        assertInstanceOf(GraphicsFileFilter.class, file("HIRES", 8192).getSuggestedFilter());
        assertInstanceOf(GraphicsFileFilter.class, file("DHIRES", 16384).getSuggestedFilter());
    }

    @Test
    public void completeBinaryRawReadKeepsHeadersAndListPadding() throws DiskFullException {
        DosFileEntry entry = file("LARGE", 40000);
        byte[] expected = new byte[158 * 256];
        AppleUtil.setWordValue(expected, 0, 0x2000);
        AppleUtil.setWordValue(expected, 2, 40000);
        Arrays.fill(expected, 4, 40004, (byte) 0xaa);

        assertArrayEquals(expected, disk.getFileData(entry));
        assertArrayEquals(Arrays.copyOfRange(expected, 4, 40004), entry.getFileData());
    }

    @Test
    public void completeTextRawReadKeepsListPadding() throws DiskFullException {
        DosFileEntry entry = disk.createFile();
        entry.setFilename("TEXT");
        entry.setFiletype("T");
        byte[] text = new byte[40000];
        Arrays.fill(text, (byte) 0xc1);
        entry.setFileData(text);

        byte[] expected = Arrays.copyOf(text, 158 * 256);
        assertArrayEquals(expected, disk.getFileData(entry));
        assertArrayEquals(expected, entry.getFileData());
    }

    @Test
    public void randomAccessTextRawReadKeepsPaddingAtAnUnwrittenRecord() throws DiskFullException {
        DosFileEntry entry = disk.createFile();
        entry.setFilename("RANDOM");
        entry.setFiletype("T");
        byte[] records = new byte[512];
        Arrays.fill(records, 0, 256, (byte) 0xc1);
        Arrays.fill(records, 256, 512, (byte) 0xc2);
        entry.setFileData(records);

        // Leave the second record unwritten and place the second sector at the third record.
        byte[] list = disk.readSector(entry.getTrack(), entry.getSector());
        int second = 0x0c + 2;
        System.arraycopy(list, second, list, second + 2, 2);
        Arrays.fill(list, second, second + 2, (byte) 0);
        disk.writeSector(entry.getTrack(), entry.getSector(), list);

        byte[] expected = new byte[512];
        Arrays.fill(expected, 0, 256, (byte) 0xc1);
        assertArrayEquals(expected, disk.getFileData(entry));
        assertArrayEquals(expected, entry.getFileData());
    }

    @Test
    public void basicPayloadIsLimitedToReadableBytes() throws DiskFullException {
        for (String type : new String[] { "A", "I" }) {
            DosFileEntry entry = disk.createFile();
            entry.setFilename("BASIC" + type);
            entry.setFiletype(type);
            byte[] raw = new byte[256];
            AppleUtil.setWordValue(raw, 0, 300);
            disk.setFileData(entry, raw);

            assertEquals(254, entry.getFileData().length);
        }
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
