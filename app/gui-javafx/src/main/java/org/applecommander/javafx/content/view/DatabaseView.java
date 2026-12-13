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
package org.applecommander.javafx.content.view;

import javafx.geometry.Pos;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.DatabaseConverter;
import org.applecommander.filestore.FileEntry;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.content.FileContentWindow;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class DatabaseView extends BaseTableView {
    private final DatabaseConverter converter;
    private final String databaseProductName;
    private final String fileTypeText;

    public DatabaseView(FileContentWindow parent) {
        FileEntry fileEntry = parent.getFileEntry();
        this.fileTypeText = fileEntry.getProdosAttributes().fileTypeText();
        this.converter = ConverterRepository.getDatabase(fileEntry).orElseThrow();

        super(parent);

        String databaseProductName = "";
        try {
            DatabaseEventHandler handler = new DatabaseEventHandler();
            converter.convert(handler);
            setHeaders(handler.getHeaders());
            setData(handler.getRows());
            databaseProductName = handler.getName();
            refresh();
        } catch (Throwable t) {
            FxUtils.showErrorDialog("Error converting database", t);
        }
        this.databaseProductName = databaseProductName;
    }


    /// Get the toggle button configuration. The `FileContentWindow` will set up the toolbar
    /// with this button. When the button is clicked, the view will be displayed.
    @Override
    public ButtonConfig getButtonConfig() {
        return new ButtonConfig(fileTypeText, "view-database.png");
    }

    /// Additional text for the status bar.
    @Override
    public String getStatusText() {
        return databaseProductName;
    }

    public static class DatabaseEventHandler implements DatabaseConverter.EventHandler {
        private final List<RowData> rows = new ArrayList<>();
        private String name;
        private List<String> headers;

        public String getName() {
            return name;
        }
        public List<String> getHeaders() {
            return headers;
        }
        public List<RowData> getRows() {
            return rows;
        }

        /// Indicates the name (and version, if applicable) of the source application.
        @Override
        public void name(String name) {
            this.name = name;
        }

        /// Column headers for each column.
        @Override
        public void headers(List<String> headers) {
            this.headers = headers;
        }

        /// Initiate a new row.
        @Override
        public DatabaseConverter.RowHandler newRow() {
            DatabaseRowHandler handler = new DatabaseRowHandler();
            rows.add(handler.getRow());
            return handler;
        }
    }

    public static class DatabaseRowHandler implements DatabaseConverter.RowHandler {
        private final RowData row;

        public RowData getRow() {
            return row;
        }

        public DatabaseRowHandler() {
            this.row = new RowData();
        }

        /// Add an empty value.
        @Override
        public void emptyValue() {
            this.row.add(CellData.EMPTY_CELL);
        }

        /// Add a value with a string value.
        @Override
        public void stringValue(String string) {
            this.row.add(new StringCellData(Pos.CENTER_LEFT, string));
        }

        /// Add a date value.
        @Override
        public void dateValue(DateTimeFormatter formatter, LocalDate date) {
            this.row.add(new LocalDateCellData(Pos.CENTER_LEFT, formatter, date));
        }

        /// Add a time value.
        @Override
        public void timeValue(DateTimeFormatter formatter, LocalTime time) {
            this.row.add(new LocalTimeCellData(Pos.CENTER_LEFT, formatter, time));
        }
    }
}
