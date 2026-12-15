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

import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToolBar;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.DatabaseConverter;
import org.applecommander.converter.DatabaseConverter.ColumnHeader;
import org.applecommander.filestore.FileEntry;
import org.applecommander.generator.DatabaseCSVGenerator;
import org.applecommander.generator.DatabaseTABGenerator;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.content.FileContentWindow;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DatabaseView extends BaseTableView {
    private final DatabaseConverter converter;
    private final String databaseProductName;
    private final String fileTypeText;
    private final ToolBar toolBar;

    public DatabaseView(FileContentWindow parent) {
        FileEntry fileEntry = parent.getFileEntry();
        this.fileTypeText = fileEntry.getProdosAttributes().fileTypeText();
        this.converter = ConverterRepository.getDatabase(fileEntry).orElseThrow();

        super(parent);

        MenuItem exportAsHTML = new MenuItem("CSV...");
        exportAsHTML.setOnAction(this::exportFileAsCSV);
        MenuItem exportAsPDF = new MenuItem("TAB...");
        exportAsPDF.setOnAction(this::exportFileAsTAB);
        MenuButton exportButton = FxUtils.createMenuButton("export-document.png", "Export");
        exportButton.getItems().addAll(exportAsHTML, exportAsPDF);
        this.toolBar = new ToolBar(getToggleSearchBarButton(), exportButton);

        String databaseProductName = "";
        try {
            DatabaseEventHandler handler = new DatabaseEventHandler();
            converter.convert(handler);
            setHeaders(handler.getHeaders().stream().map(ColumnHeader::text).toList());
            setData(handler.getRows());
            databaseProductName = handler.getName();
            refresh();
        } catch (Throwable t) {
            FxUtils.showErrorDialog("Error converting database", t);
        }
        this.databaseProductName = databaseProductName;
    }

    public void exportFileAsCSV(ActionEvent event) {
        FxUtils.getExportFileName(parent.getStage(), "Export as CSV", "CSV File", "*.csv").ifPresent(file -> {
            try {
                DatabaseCSVGenerator generator = new DatabaseCSVGenerator();
                converter.convert(generator);
                Files.write(file.toPath(), generator.getCSV().getBytes());
            } catch (IOException e) {
                FxUtils.showErrorDialog("Error exporting as CSV file", e);
            }
        });
    }

    public void exportFileAsTAB(ActionEvent event) {
        FxUtils.getExportFileName(parent.getStage(), "Export as TAB", "TAB File", "*.tab").ifPresent(file -> {
            try {
                DatabaseTABGenerator generator = new DatabaseTABGenerator();
                converter.convert(generator);
                Files.write(file.toPath(), generator.getTAB().getBytes());
            } catch (IOException e) {
                FxUtils.showErrorDialog("Error exporting as tab delimited file", e);
            }
        });
    }

    /// Get the toggle button configuration. The `FileContentWindow` will set up the toolbar
    /// with this button. When the button is clicked, the view will be displayed.
    @Override
    public ButtonConfig getButtonConfig() {
        return new ButtonConfig(fileTypeText, "view-database.png");
    }

    /// Provide any additional toolbar items. Note that a single button can be returned
    /// with as a `Button` but multiple buttons should be in an `HBox` or similar
    /// container.
    @Override
    public Optional<Node> getAdditionalToolbarButtons() {
        return Optional.of(toolBar);
    }

    /// Perform a copy of the contents as tab-delimited to the clipboard.
    @Override
    public void copy() {
        DatabaseTABGenerator generator = new DatabaseTABGenerator();
        converter.convert(generator);

        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(generator.getTAB());
        clipboard.setContent(content);
    }

    /// Additional text for the status bar.
    @Override
    public String getStatusText() {
        return databaseProductName;
    }

    public static class DatabaseEventHandler implements DatabaseConverter.EventHandler {
        private final List<RowData> rows = new ArrayList<>();
        private String name;
        private List<ColumnHeader> headers;

        public String getName() {
            return name;
        }
        public List<ColumnHeader> getHeaders() {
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
        public void headers(List<ColumnHeader> headers) {
            this.headers = headers;
        }

        /// Initiate a new row.
        @Override
        public DatabaseConverter.RowHandler newRow() {
            List<Pos> alignments = new ArrayList<>();
            if (headers != null) {
                headers.stream()
                       .map(ColumnHeader::alignment)
                       .map(ViewHelper::toPos)
                       .forEach(alignments::add);
            }
            DatabaseRowHandler handler = new DatabaseRowHandler(alignments);
            rows.add(handler.getRow());
            return handler;
        }
    }

    public static class DatabaseRowHandler implements DatabaseConverter.RowHandler {
        private final RowData row;
        private final List<Pos> alignments;

        public DatabaseRowHandler(List<Pos> alignments) {
            this.row = new RowData();
            this.alignments = alignments;
        }

        public RowData getRow() {
            return row;
        }

        /// Determine the "current" column alignment. This relies on RowData *NOT* having
        /// the current row added until the alignment has been retrieved. If we are somehow
        /// out of sync in the alignment values, supply a default value.
        public Pos getColumnAlignment() {
            if (row.size() < alignments.size()) {
                return alignments.get(row.size());
            }
            return Pos.CENTER_LEFT;
        }

        /// Add an empty value.
        @Override
        public void emptyValue() {
            this.row.add(CellData.EMPTY_CELL);
        }

        /// Add a value with a string value.
        @Override
        public void stringValue(String string) {
            this.row.add(new StringCellData(getColumnAlignment(), string));
        }

        /// Add an integer value with format string.
        @Override
        public void integerValue(String fmt, int value) {
            this.row.add(new IntegerCellData(getColumnAlignment(), fmt, value));
        }

        /// Add a date value.
        @Override
        public void dateValue(DateTimeFormatter formatter, LocalDate date) {
            this.row.add(new LocalDateCellData(getColumnAlignment(), formatter, date));
        }

        /// Add a time value.
        @Override
        public void timeValue(DateTimeFormatter formatter, LocalTime time) {
            this.row.add(new LocalTimeCellData(getColumnAlignment(), formatter, time));
        }
    }
}
