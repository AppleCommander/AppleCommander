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

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.applecommander.converter.AppleWorksCommon.makeVersionText;

/// Converts an AppleWorks Database (ADB) document to a data stream.
///
/// Two header layouts exist. AppleWorks 1.x to 3.0 write the layout of File Type Note $19:
/// a header of 357 bytes plus 22 bytes per category (up to 30), then 600-byte reports.
/// AppleWorks 4 and 5 write a wider layout: a 1,098-byte fixed header plus 22 bytes per
/// category (up to 60), 768-byte reports, then the category rules and the background text
/// of the single-record layout, and only then the records. A wide report whose byte +682 is
/// nonzero is followed by that many slot records, and when header +724 is nonzero one
/// lookup-file record sits between the rules and the background text; each is a length byte
/// and that many bytes. They also store four-digit years (date marker $13 or $C2) and may
/// use $14 as the time marker. The layout is told apart by the header length. Apple II
/// File Type Note $19 (AppleWorks Data Base File) covers AppleWorks 1.x to 3.0 only; the
/// AppleWorks 4 and 5 layout described here comes from examining files saved by
/// AppleWorks 5.1.
public class AppleWorksDatabaseConverter implements DatabaseConverter {
    public static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("MMM dd yy");
    public static final DateTimeFormatter FULL_YEAR_DATE_FORMATTER = DateTimeFormatter.ofPattern("MMM dd yyyy");
    public static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("h:mm a");

    private static final int CLASSIC_FIXED_HEADER = 357;
    private static final int WIDE_FIXED_HEADER = 1098;
    private static final int CATEGORY_NAME_LENGTH = 22;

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
        // Header offsets below are absolute; the header buffer includes the length word.
        int headerSize = data.getUnsignedShort(0) + 2;
        DataBuffer header = data.readBuffer(headerSize);
        int numCategories = header.getUnsignedByte(35);
        boolean wide = headerSize == WIDE_FIXED_HEADER + numCategories * CATEGORY_NAME_LENGTH;
        int numRecords = header.getUnsignedShort(36) & 0x7fff;
        int numReports = header.getUnsignedByte(38);
        int dbMinVers = header.getUnsignedByte(wide ? 346 : 218);
        handler.name(makeVersionText("AppleWorks DB", dbMinVers));

        List<ColumnHeader> categories = new ArrayList<>();
        header.position(headerSize - numCategories * CATEGORY_NAME_LENGTH);
        for (int i = 0; i < numCategories; i++) {
            categories.add(new ColumnHeader(header.readPascalString(CATEGORY_NAME_LENGTH), Alignment.DEFAULT));
        }
        handler.headers(categories);

        // Skip all the reports, and the slot records after each wide report.
        for (int i = 0; i < numReports; i++) {
            DataBuffer report = data.readBuffer(wide ? 768 : 600);
            int slotRecords = wide ? report.getUnsignedByte(682) : 0;
            for (int k = 0; k < slotRecords; k++) {
                data.readBuffer(data.readUnsignedByte());
            }
        }
        if (wide) {
            // Category rules: from category +$1D7 to category +$1D8, each a category number,
            // a length, then that many bytes.
            int lastRule = header.getUnsignedByte(0x1d8);
            if (header.getUnsignedByte(0x1d7) != 0) {
                while (true) {
                    int category = data.readUnsignedByte();
                    data.readBuffer(data.readUnsignedByte());
                    if (category >= lastRule) break;
                }
            }
            // The lookup-file record: a length byte then that many bytes.
            if (header.getUnsignedByte(724) != 0) {
                data.readBuffer(data.readUnsignedByte());
            }
            // Background text lines: each a length byte then that many bytes.
            int lines = header.getUnsignedByte(0x15f);
            for (int i = 0; i < lines; i++) {
                data.readBuffer(data.readUnsignedByte());
            }
        }

        // First record is "standard values" and is not part of the record count
        readRowData(new IgnoreEverythingRowHandler(), data, numCategories);
        for (int i = 0; i < numRecords; i++) {
            if (data.remainingBytes() < 2 || data.getUnsignedShort(data.position()) == 0xffff) {
                break;  // fewer records than the header says
            }
            readRowData(handler.newRow(), data, numCategories);
        }
    }

    /// Read one record, emitting a value for every category it covers.
    public void readRowData(RowHandler handler, DataBuffer data) {
        readRowData(handler, data, Integer.MAX_VALUE);
    }

    /// Read one record, emitting at most `numCategories` values. AppleWorks 4 and 5 keep a
    /// hidden entry after the last category; it is not a value.
    public void readRowData(RowHandler handler, DataBuffer data, int numCategories) {
        int size = data.readUnsignedShort();
        DataBuffer record = data.readBuffer(size);
        int category = 0;
        while (record.hasRemaining()) {
            int control = record.readUnsignedByte();
            if (control == 0xff) {
                // End of record
                break;
            }
            else if (control < 0x80) {
                DataBuffer field = record.readBuffer(control);
                if (category++ < numCategories) {
                    readValue(handler, field);
                }
            }
            else {
                int num = control - 0x80;
                while (num-- > 0) {
                    if (category++ < numCategories) {
                        handler.emptyValue();
                    }
                }
            }
        }
    }

    private void readValue(RowHandler handler, DataBuffer field) {
        int marker = field.getUnsignedByte(0);
        int length = field.limit();
        if ((marker == 0xc0 && length == 6) || ((marker == 0x13 || marker == 0xc2) && length == 8)) {
            int yearDigits = length - 4;
            int year = readASCIINumber(field, 1, yearDigits);
            int month = readASCIICode(field, 1 + yearDigits) + 1;
            int day = readASCIINumber(field, 2 + yearDigits, 2);
            if (yearDigits == 2) year += 1900;
            try {
                handler.dateValue(yearDigits == 2 ? DATE_FORMATTER : FULL_YEAR_DATE_FORMATTER,
                        LocalDate.of(year, month, day));
            } catch (DateTimeException e) {
                // A date without a day (or one that does not exist): show it as stored.
                String monthName = month >= 1 && month <= 12
                        ? Month.of(month).getDisplayName(TextStyle.SHORT, Locale.US) : "?";
                String yearText = new String(field.slice(1, yearDigits).asBytes());
                handler.stringValue(day == 0 ? monthName + " " + yearText : monthName + " " + day + " " + yearText);
            }
        }
        else if ((marker == 0xd4 || marker == 0x14) && length == 4) {
            int hour = readASCIICode(field, 1);
            int minute = readASCIINumber(field, 2, 2);
            try {
                handler.timeValue(TIME_FORMATTER, LocalTime.of(hour, minute));
            } catch (DateTimeException e) {
                handler.stringValue(new String(field.slice(1, 3).asBytes()));
            }
        }
        else {
            handler.stringValue(new String(field.asBytes()));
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
