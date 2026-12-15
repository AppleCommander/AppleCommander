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
import org.applecommander.converter.Alignment;
import org.applecommander.converter.SpreadsheetConverter;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class SpreadsheetCSVGenerator implements SpreadsheetConverter.EventHandler {
    private final DateTimeFormatter STANDARD_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final boolean showFormulas;
    private final StringWriter sw;
    private final CsvWriter writer;
    private final List<String> rowData = new ArrayList<>();
    private int currentRow = 0;

    public SpreadsheetCSVGenerator(boolean showFormulas) {
        this.showFormulas = showFormulas;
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
        writer.writeRecord(rowData);
        rowData.clear();
    }

    /// Indicates the name (and version, if applicable) of the source application.
    @Override
    public void name(String name) {
        // Do Nothing
    }

    /// Set the current row number. If the row exists, the cells will be added. If the row does not exist,
    /// this is a new row.  If there is a large gap in rows, all those blank rows should be created.
    @Override
    public void setRowNumber(int rowNumber) {
        while (currentRow < rowNumber) {
            flushRow();
            currentRow++;
        }
    }

    /// Add an empty cell.
    @Override
    public void emptyCell() {
        rowData.add("");
    }

    /// Add a cell with a number constant. `fmt` is the format string determined by the converter.
    @Override
    public void numberCell(String fmt, double value) {
        rowData.add(Double.toString(value));
    }

    /// Add a cell with a number function and its current value.
    @Override
    public void numberFormulaCell(String fmt, double value, String expression) {
        rowData.add(showFormulas ? expression : Double.toString(value));
    }

    /// Add a cell with a string value.
    @Override
    public void stringCell(String string, Alignment alignment) {
        rowData.add(string);
    }

    /// Add a cell with a string function and its current value.
    @Override
    public void stringFormulaCell(String string, Alignment alignment, String expression) {
        rowData.add(showFormulas ? expression : string);
    }

    /// Add a cell with a date value.
    @Override
    public void dateCell(DateTimeFormatter formatter, LocalDate date) {
        rowData.add(STANDARD_DATE_FORMAT.format(date));
    }

    /// Add a cell with a date function and its current value.
    @Override
    public void dateFormulaCell(DateTimeFormatter formatter, LocalDate date, String expression) {
        rowData.add(showFormulas ? expression : STANDARD_DATE_FORMAT.format(date));
    }
}
