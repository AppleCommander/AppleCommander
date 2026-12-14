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
package org.applecommander.generator;

import de.siegmar.fastcsv.writer.CsvWriter;
import org.applecommander.converter.DatabaseConverter;
import org.applecommander.converter.DatabaseConverter.ColumnHeader;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class DatabaseCSVGenerator implements DatabaseConverter.EventHandler, DatabaseConverter.RowHandler {
    private final StringWriter sw;
    private final CsvWriter writer;
    private final List<String> rowData = new ArrayList<>();

    public  DatabaseCSVGenerator() {
        this.sw = new StringWriter();
        this.writer = CsvWriter.builder().build(sw);
    }

    public String getCSV() {
        try {
            flushRow();
            writer.close();
            return sw.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void flushRow() {
        if (!rowData.isEmpty()) {
            writer.writeRecord(rowData);
        }
        rowData.clear();
    }

    /// Indicates the name (and version, if applicable) of the source application.
    @Override
    public void name(String name) {
        // Ignore
    }

    /// Column headers for each column.
    @Override
    public void headers(List<ColumnHeader> headers) {
        writer.writeRecord(headers.stream().map(ColumnHeader::text).toList());
    }

    /// Initiate a new row.
    @Override
    public DatabaseConverter.RowHandler newRow() {
        flushRow();
        return this;
    }

    /// Add an empty value.
    @Override
    public void emptyValue() {
        this.rowData.add("");
    }

    /// Add a value with a string value.
    @Override
    public void stringValue(String string) {
        this.rowData.add(string);
    }

    /// Add an integer value with format string.
    @Override
    public void integerValue(String fmt, int value) {
        this.rowData.add(String.format(fmt, value));
    }

    /// Add a date value.
    @Override
    public void dateValue(DateTimeFormatter formatter, LocalDate date) {
        this.rowData.add(formatter.format(date));
    }

    /// Add a time value.
    @Override
    public void timeValue(DateTimeFormatter formatter, LocalTime time) {
        this.rowData.add(formatter.format(time));
    }
}
