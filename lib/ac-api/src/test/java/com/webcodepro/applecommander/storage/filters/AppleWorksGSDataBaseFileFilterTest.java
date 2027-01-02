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
package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** AppleWorks GS databases ($52/$8010) show as CSV, built from synthetic files. */
public class AppleWorksGSDataBaseFileFilterTest {

    @Test
    public void fieldsAndRecordsOfEveryTypeBecomeCsv() throws Exception {
        Database db = new Database(1, 1);
        db.field("Name", 0).field("Count", 1).field("Seen", 2).field("At", 3);
        db.record(db.text("Café \"Bleu\""), db.number(12.5), db.date(1987, 3, 5), db.time(24, 30, 0));
        db.record(db.text("Wren"), Database.EMPTY, db.date(2026, 12, 23), db.time(12, 5, 9));
        db.record(Database.NONE, db.number(-3), Database.NONE, Database.NONE);

        assertEquals("""
                "Name","Count","Seen","At"
                "Café ""Bleu\"\"\","12.5","1987-03-05","12:30:00"
                "Wren",,"2026-12-23","00:05:09"
                ,"-3",,
                """, csv(db.build()));
    }

    @Test
    public void calculatedErrorPictureAndOddValues() throws Exception {
        Database db = new Database(1, 1);
        db.field("Total", 1).field("Photo", 4).field("Odd", 2);
        db.record(Database.ERROR, db.raw(new byte[] { 1, 2 }), db.raw(new byte[] { 0x01, 0x0F, 0x50, 0x00 }));

        assertEquals("""
                "Total","Photo","Odd"
                "Error","(picture)","hex:010F5000"
                """, csv(db.build()));
    }

    @Test
    public void infiniteAndNotANumberValuesAreShown() throws Exception {
        // SANE extended: exponent $7FFF with a zero fraction is infinity, otherwise NaN.
        byte[] infinity = { 0, 0, 0, 0, 0, 0, 0, (byte) 0x80, (byte) 0xff, 0x7f };
        byte[] negativeInfinity = { 0, 0, 0, 0, 0, 0, 0, (byte) 0x80, (byte) 0xff, (byte) 0xff };
        byte[] notANumber = { 0, 0, 0, 0, 0, 0, 0, (byte) 0xc0, (byte) 0xff, 0x7f };
        Database db = new Database(1, 1);
        db.field("Value", 1);
        db.record(db.raw(infinity));
        db.record(db.raw(negativeInfinity));
        db.record(db.raw(notANumber));
        db.record(Database.EMPTY);

        assertEquals("""
                "Value"
                "Inf"
                "-Inf"
                "NaN"

                """, csv(db.build()));
    }

    @Test
    public void reportHeadingDoesNotHideTheFieldName() throws Exception {
        Database db = new Database(1, 1);
        db.fieldWithHeading("Species", "Bird Kind", 0);
        db.record(db.text("Finch"));

        assertEquals("""
                "Species"
                "Finch"
                """, csv(db.build()));
    }

    @Test
    public void blocksSpreadOverSeveralSegmentsAndTables() throws Exception {
        Database db = new Database(2, 3);
        db.field("A", 0).field("B", 1);
        db.record(db.text("one"), db.number(1));
        db.record(db.text("two"), db.number(2));

        assertEquals("""
                "A","B"
                "one","1"
                "two","2"
                """, csv(db.build()));
    }

    @Test
    public void prodosRoutesTheDatabaseToThisFilter() throws Exception {
        Database db = new Database(1, 1);
        db.field("Name", 0);
        db.record(db.text("Finch"));
        FileEntry entry = prodosFile(0x52, 0x8010, db.build());

        assertInstanceOf(AppleWorksGSDataBaseFileFilter.class, entry.getSuggestedFilter());
        assertEquals("BIRDS.csv", entry.getSuggestedFilter().getSuggestedFileName(entry));
        assertFalse(prodosFile(0x52, 0x0000, new byte[600]).getSuggestedFilter() instanceof AppleWorksGSDataBaseFileFilter);
    }

    @Test
    public void damagedFileIsRefusedByTheReader() {
        Database db = new Database(1, 1);
        db.field("Name", 0);
        db.record(db.text("Finch"));
        byte[] file = db.build();
        file[0x120] = 2;	// claims two records

        assertThrows(IllegalArgumentException.class, () -> AppleWorksGSDataBaseFileFilter.read(file));
    }

    // ---- helpers

    /** The filter's output, through a ProDOS file entry, as acx export and the viewers get it. */
    private static String csv(byte[] file) throws Exception {
        FileEntry entry = prodosFile(0x52, 0x8010, file);
        return new String(entry.getSuggestedFilter().filter(entry), StandardCharsets.UTF_8);
    }

    private static FileEntry prodosFile(int filetype, int auxtype, byte[] data) throws Exception {
        var source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "new-disk").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create("t.po", "TEST", device)[0];
        ProdosFileEntry entry = (ProdosFileEntry) disk.createFile();
        entry.setFilename("BIRDS");
        entry.setFiletype(ProdosFormatDisk.getFiletype(filetype));
        entry.setFileData(data);
        entry.setAuxiliaryType(auxtype);
        return entry;
    }

    /**
     * Builds an AppleWorks GS database file in the layout the filter documents. Blocks go
     * round-robin into the data segments and handle tables, so several of each can be tested.
     */
    private static class Database {
        static final long NONE = 0, EMPTY = 0x10000000L, ERROR = 0x40000000L;
        private final List<ByteArrayOutputStream> segments = new ArrayList<>();
        private final List<ByteArrayOutputStream> tables = new ArrayList<>();
        private final List<long[]> fields = new ArrayList<>();	// definition handle
        private final List<Long> records = new ArrayList<>();
        private final List<byte[]> fieldBlocks = new ArrayList<>();
        private int blockCount;

        Database(int dataSegments, int tableSegments) {
            for (int i = 0; i < dataSegments; i++) {
                ByteArrayOutputStream s = new ByteArrayOutputStream();
                s.writeBytes(new byte[0x4A]);	// segment header
                segments.add(s);
            }
            for (int i = 0; i < tableSegments; i++) tables.add(new ByteArrayOutputStream());
        }
        long block(byte[] bytes) {
            int segment = blockCount % segments.size();
            int table = blockCount % tables.size();
            blockCount++;
            ByteArrayOutputStream data = segments.get(segment);
            int offset = data.size();
            word(data, bytes.length);
            data.writeBytes(bytes);
            if (data.size() % 2 != 0) data.write(0);
            ByteArrayOutputStream t = tables.get(table);
            int slot = t.size();
            word(t, offset);
            word(t, 4 * (segment + 1));
            return ((long) (4 * (table + 1)) << 16) | slot;
        }
        long text(String value) {
            byte[] bytes = value.getBytes(Charset.forName("x-MacRoman"));
            byte[] block = new byte[1 + bytes.length];
            block[0] = (byte) bytes.length;
            System.arraycopy(bytes, 0, block, 1, bytes.length);
            return block(block);
        }
        long number(double value) { return block(AppleWorksGSSpreadSheetFileFilterTest.extended(value)); }
        long date(int year, int month, int day) {
            return block(new byte[] { (byte) (day - 1), (byte) (month - 1), (byte) (year - 1900), 0 });
        }
        /** The stored hour: 1 to 24, 12 is midnight and 24 noon. */
        long time(int storedHour, int minute, int second) {
            return block(new byte[] { (byte) second, (byte) minute, (byte) storedHour, 0 });
        }
        long raw(byte[] bytes) { return block(bytes); }

        Database field(String name, int type) {
            return define(name, null, type);
        }
        /** A field whose report column heading has replaced handle 58; the name is in the label. */
        Database fieldWithHeading(String name, String heading, int type) {
            return define(name, heading, type);
        }
        private Database define(String name, String heading, int type) {
            byte[] definition = new byte[0x66];
            putWord(definition, 12, type);
            if (heading == null) {
                long nameHandle = text(name);
                putDword(definition, 58, nameHandle);
                putDword(definition, 32, nameHandle);
            } else {
                long headingHandle = text(heading);
                putDword(definition, 58, headingHandle);
                putDword(definition, 62, headingHandle);
                putDword(definition, 32, text(name));
            }
            fieldBlocks.add(definition);
            return this;
        }
        Database record(long... values) {
            byte[] record = new byte[4 + 4 * values.length];
            record[0] = 9;
            for (int i = 0; i < values.length; i++) putDword(record, 4 + 4 * i, values[i]);
            records.add(block(record));
            return this;
        }
        byte[] build() {
            // Field definitions point at the next one, so write them last to first.
            long next = 0;
            for (int i = fieldBlocks.size() - 1; i >= 0; i--) {
                putDword(fieldBlocks.get(i), 50, next);
                next = block(fieldBlocks.get(i));
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(new byte[0x1EE]);	// header; counts and the first field are set below
            dword(out, 4L * records.size() + 4);
            for (long r : records) dword(out, r);
            dword(out, 0xFFFFFFFFL);
            dword(out, 0);	// empty display-order list
            byte[] control = new byte[0x18];
            control[0] = 'H'; control[1] = 'e'; control[2] = 'a'; control[3] = 'p';
            putWord(control, 0x0C, 4 * tables.size());
            putWord(control, 0x0E, 4 * segments.size());
            dword(out, control.length);
            out.writeBytes(control);
            for (ByteArrayOutputStream s : segments) {
                dword(out, s.size());
                out.writeBytes(s.toByteArray());
            }
            for (int i = tables.size() - 1; i >= 0; i--) {	// newest first
                dword(out, tables.get(i).size());
                out.writeBytes(tables.get(i).toByteArray());
            }
            dword(out, 0);	// no pictures
            byte[] file = out.toByteArray();
            putWord(file, 0x11C, fieldBlocks.size());
            putWord(file, 0x120, records.size());
            putDword(file, 0x15E, next);
            return file;
        }
    }

    private static void putWord(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >> 8);
    }
    private static void putDword(byte[] data, int offset, long value) {
        putWord(data, offset, (int) value & 0xffff);
        putWord(data, offset + 2, (int) (value >>> 16) & 0xffff);
    }
    private static void word(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }
    private static void dword(ByteArrayOutputStream out, long value) {
        word(out, (int) value & 0xffff);
        word(out, (int) (value >>> 16) & 0xffff);
    }
}
