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

import org.applecommander.converter.DatabaseConverter.ColumnHeader;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.HexDumpUtil;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppleWorksDatabaseConverterTest {
    @Test
    public void test() {
        final byte[] data = HexDumpUtil.loadByteSampleFromText("""
                .hexdump
                00000000  bb 01 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                00000010  00 00 00 00 00 00 00 00  00 00 44 01 00 00 01 44  |..........D....D|
                00000020  07 01 2f 04 02 00 00 01  00 01 10 10 10 10 10 10  |../.............|
                00000030  10 10 10 10 10 10 10 10  10 10 10 10 10 10 10 10  |................|
                00000040  10 10 10 10 10 10 10 10  00 00 00 00 00 00 01 02  |................|
                00000050  03 04 05 06 07 08 09 0a  0b 0c 0d 0e 0f 10 11 12  |................|
                00000060  13 14 15 16 17 18 19 1a  1b 1c 1d 1e 00 00 00 00  |................|
                00000070  00 00 01 01 01 01 00 00  00 00 00 00 00 00 00 00  |................|
                00000080  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                00000090  00 00 00 00 00 00 07 08  09 0a 00 00 00 00 00 00  |................|
                000000a0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                000000b0  00 00 00 00 00 00 00 00  00 00 01 02 03 04 00 00  |................|
                000000c0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                000000d0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 04 00  |................|
                000000e0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                *
                00000160  00 00 00 00 00 04 4e 61  6d 65 67 6f 72 79 20 31  |......Namegory 1|
                00000170  00 00 00 00 00 00 00 00  00 00 00 04 44 61 74 65  |............Date|
                00000180  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                00000190  00 04 54 69 6d 65 00 00  00 00 00 00 00 00 00 00  |..Time..........|
                000001a0  00 00 00 00 00 00 00 04  54 65 78 74 00 00 00 00  |........Text....|
                000001b0  00 00 00 00 00 00 00 00  00 00 00 00 00 01 00 ff  |................|
                000001c0  21 00 03 4a 6f 65 06 c0  39 30 4c 31 32 04 d4 4d  |!..Joe..90L12..M|
                000001d0  30 30 0f 53 74 75 66 66  20 67 6f 65 73 20 68 65  |00.Stuff goes he|
                000001e0  72 65 ff 1b 00 04 4a 69  6c 6c 06 c0 38 36 41 31  |re....Jill..86A1|
                000001f0  35 04 d4 53 30 30 08 48  69 20 54 68 65 72 65 ff  |5..S00.Hi There.|
                00000200  ff ff                                             |..|
                00000202
                """);

        final List<String> expectedHeaders = List.of("Name", "Date", "Time", "Text");
        final List<List<CapturedValue>> expectedRecords = List.of(
            List.of(string("Joe"), date(1990, 12, 12), time(12, 0), string("Stuff goes here")),
            List.of(string("Jill"), date(1986, 1, 15), time(18, 0), string("Hi There"))
        );

        DatabaseConverter converter = new AppleWorksDatabaseConverter(DataBuffer.wrap(data));
        DatabaseCaptureHandler capture = new DatabaseCaptureHandler();
        converter.convert(capture);

        assertEquals("AppleWorks DB", capture.getName());
        assertEquals(expectedHeaders, capture.getHeaders());
        assertEquals(expectedRecords, capture.getRecords());
    }

    public CapturedValue string(String value) {
        return new CapturedValue(value, value);
    }
    public CapturedValue date(int year, int month, int day) {
        final LocalDate localDate = LocalDate.of(year, month, day);
        return new CapturedValue(localDate, AppleWorksDatabaseConverter.DATE_FORMATTER.format(localDate));
    }
    public CapturedValue time(int hour, int minute) {
        final LocalTime localTime = LocalTime.of(hour, minute);
        return new CapturedValue(localTime, AppleWorksDatabaseConverter.TIME_FORMATTER.format(localTime));
    }

    /// This is the captured value from the conversion. Both the object value and the formatted text value.
    public record CapturedValue(Object value, String text) {}

    public static class DatabaseCaptureHandler implements DatabaseConverter.EventHandler {
        private String name;
        private List<String> headers;
        private List<List<CapturedValue>> records = new ArrayList<>();

        public String getName() {
            return name;
        }
        public List<String> getHeaders() {
            return headers;
        }
        public List<List<CapturedValue>> getRecords() {
            return records;
        }

        /// Indicates the name (and version, if applicable) of the source application.
        @Override
        public void name(String name) {
            this.name = name;
        }

        /// Column headers for each column.
        @Override
        public void headers(List<ColumnHeader> headers) {
            this.headers = headers.stream().map(ColumnHeader::text).toList();
        }

        /// Initiate a new row.
        @Override
        public DatabaseConverter.RowHandler newRow() {
            List<CapturedValue> rowData = new ArrayList<>();
            records.add(rowData);
            return new RowCaptureHandler(rowData);
        }
    }

    public static class RowCaptureHandler implements DatabaseConverter.RowHandler {
        private final List<CapturedValue> rowData;

        public RowCaptureHandler(List<CapturedValue> rowData) {
            this.rowData = rowData;
        }

        /// Add an empty value.
        @Override
        public void emptyValue() {
            this.rowData.add(new CapturedValue(null, null));
        }

        /// Add a value with a string value.
        @Override
        public void stringValue(String string) {
            this.rowData.add(new CapturedValue(string, string));
        }

        /// Add an integer value with format string.
        @Override
        public void integerValue(String fmt, int value) {
            this.rowData.add(new CapturedValue(value, String.format(fmt, value)));
        }

        /// Add a date value.
        @Override
        public void dateValue(DateTimeFormatter formatter, LocalDate date) {
            this.rowData.add(new CapturedValue(date, formatter.format(date)));
        }

        /// Add a time value.
        @Override
        public void timeValue(DateTimeFormatter formatter, LocalTime time) {
            this.rowData.add(new CapturedValue(time, formatter.format(time)));
        }
    }
}
