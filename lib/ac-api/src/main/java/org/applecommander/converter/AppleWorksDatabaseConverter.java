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
package org.applecommander.converter;

import org.applecommander.filestore.FileEntry;
import org.applecommander.util.DataBuffer;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static org.applecommander.converter.AppleWorksCommon.makeVersionText;

/// Converts an AppleWorks Database (ADB) document to a data stream.
public class AppleWorksDatabaseConverter implements DatabaseConverter {
    public static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("MMM dd yy");
    public static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm a");

    private final DataBuffer data;

    public AppleWorksDatabaseConverter(FileEntry fileEntry) {
        this(fileEntry.getDataFork());
    }
    public AppleWorksDatabaseConverter(DataBuffer data) {
        this.data = data;
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler handler) {
        data.position(0);
        int headerSize = data.readUnsignedShort();
        // Note: All header offsets will be -2 due to prior read.
        DataBuffer header = data.readBuffer(headerSize);
        int numCategories = header.getUnsignedByte(33);
        int numRecords = header.getUnsignedShort(34) & 0x7fff;
        int numReports = header.getUnsignedByte(36);
        int dbMinVers = header.getUnsignedByte(216);
        handler.name(makeVersionText("AppleWorks DB", dbMinVers));

        List<ColumnHeader> categories = new ArrayList<>();
        header.position(355);
        for (int i = 0; i < numCategories; i++) {
            categories.add(new ColumnHeader(header.readPascalString(22), Alignment.DEFAULT));
        }
        handler.headers(categories);

        // Skip all the reports.
        for (int i = 0; i < numReports; i++) {
            data.readBuffer(600);
        }

        // First record is "standard values" and is not part of the record count
        readRowData(new IgnoreEverythingRowHandler(), data);
        for (int i = 0; i < numRecords; i++) {
            readRowData(handler.newRow(), data);
        }
    }

    public void readRowData(RowHandler handler, DataBuffer data) {
        int size = data.readUnsignedShort();
        DataBuffer record = data.readBuffer(size);
        while (record.hasRemaining()) {
            int control = record.readUnsignedByte();
            if (control < 0x80) {
                DataBuffer field = record.readBuffer(control);
                switch (field.getUnsignedByte(0)) {
                    case 0xc0 -> {
                        int year = 1900 + readASCIINumber(field, 1, 2);
                        int month = readASCIICode(field, 3) + 1;
                        int day = readASCIINumber(field, 4, 2);
                        final LocalDate localDate = LocalDate.of(year, month, day);
                        handler.dateValue(DATE_FORMATTER, localDate);
                    }
                    case 0xd4 -> {
                        int hour = readASCIICode(field, 1);
                        int minute = readASCIINumber(field, 2, 2);
                        final LocalTime localTime = LocalTime.of(hour, minute);
                        handler.timeValue(TIME_FORMATTER, localTime);
                    }
                    default -> {
                        final String string = new String(field.asBytes());
                        handler.stringValue(string);
                    }
                }
            }
            else if (control < 0x9e) {
                int num = control - 0x80;
                while (num-- > 0) {
                    handler.emptyValue();
                }
            }
            else if (control == 0xff) {
                // End of record
                break;
            }
        }
    }

    /// This fake `RowHandler` is used to read and ignore the standard values.
    public static class IgnoreEverythingRowHandler implements RowHandler {
        @Override
        public void emptyValue() {}
        @Override
        public void stringValue(String string) {}
        @Override
        public void integerValue(String fmt, int value) {}
        @Override
        public void dateValue(DateTimeFormatter formatter, LocalDate date) {}
        @Override
        public void timeValue(DateTimeFormatter formatter, LocalTime time) {}
    }

    /// Read an ASCII-encoded number. That is, read 0x35 ('5') as decimal 5.
    public int readASCIINumber(DataBuffer data, int start, int length) {
        int num = 0;
        for (int i = start; i < start+length; i++) {
            int ch = data.getUnsignedByte(i);
            num *= 10;
            if (ch != ' ') {
                num += (ch - '0');
            }
        }
        return num;
    }

    /// Read an ASCII-coded number. That is, read an 'A' as 0 and 'E' as 5, etc.
    public int readASCIICode(DataBuffer data, int pos) {
        return data.getUnsignedByte(pos) - 'A';
    }
}
