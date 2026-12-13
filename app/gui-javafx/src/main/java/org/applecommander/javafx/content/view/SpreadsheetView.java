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

import javafx.beans.property.BooleanProperty;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.SpreadsheetConverter;
import org.applecommander.filestore.FileEntry;
import org.applecommander.generator.SpreadsheetCSVGenerator;
import org.applecommander.generator.SpreadsheetTABGenerator;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.content.FileContentWindow;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/// Spreadsheet view.
public class SpreadsheetView extends BaseTableView {
    private final SpreadsheetConverter converter;
    private final String fileTypeText;
    private final ToolBar toolBar;
    private final String versionInformation;
    private final ToggleButton showFormulasButton;

    public SpreadsheetView(FileContentWindow parent) {
        super(parent);

        FileEntry fileEntry = parent.getFileEntry();
        this.converter = ConverterRepository.getSpreadsheet(fileEntry).orElseThrow();
        this.fileTypeText = fileEntry.getProdosAttributes().fileTypeText();

        this.showFormulasButton = FxUtils.createOnOffButton("view-formulas.png", "view-formulas.png",
                "Fns", _ -> refresh());
        MenuItem exportAsHTML = new MenuItem("CSV...");
        exportAsHTML.setOnAction(this::exportFileAsCSV);
        MenuItem exportAsPDF = new MenuItem("TAB...");
        exportAsPDF.setOnAction(this::exportFileAsTAB);
        MenuButton exportButton = FxUtils.createMenuButton("export-document.png", "Export");
        exportButton.getItems().addAll(exportAsHTML, exportAsPDF);
        this.toolBar = new ToolBar(showFormulasButton, exportButton);

        String versionInformation = "";
        try {
            SpreadsheetEventHandler handler = new SpreadsheetEventHandler(showFormulasButton.selectedProperty());
            converter.convert(handler);
            setData(handler.getRowData());
            versionInformation = handler.getName();
        } catch (Throwable t) {
            FxUtils.showErrorDialog("Error converting spreadsheet", t);
        }
        this.versionInformation = versionInformation;
        refresh();
    }

    public void exportFileAsCSV(ActionEvent event) {
        FxUtils.getExportFileName(parent.getStage(), "Export as CSV", "CSV File", "*.csv").ifPresent(file -> {
            try {
                SpreadsheetCSVGenerator generator = new SpreadsheetCSVGenerator(showFormulasButton.isSelected());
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
                SpreadsheetTABGenerator generator = new SpreadsheetTABGenerator(showFormulasButton.isSelected());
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
        return new ButtonConfig(fileTypeText, "view-spreadsheet.png");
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
        SpreadsheetTABGenerator generator = new SpreadsheetTABGenerator(showFormulasButton.isSelected());
        converter.convert(generator);

        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(generator.getTAB());
        clipboard.setContent(content);
    }

    /// Additional text for the status bar.
    @Override
    public String getStatusText() {
        return this.versionInformation;
    }

    public static class SpreadsheetEventHandler implements SpreadsheetConverter.EventHandler {
        private final List<RowData> rows = new ArrayList<>();
        private final BooleanProperty showFormulasProperty;
        private RowData currentRow;
        private String name;

        public SpreadsheetEventHandler(BooleanProperty showFormulasProperty) {
            this.showFormulasProperty = showFormulasProperty;
        }

        public String getName() {
            return name;
        }

        public List<RowData> getRowData() {
            return rows;
        }

        public Pos toPos(SpreadsheetConverter.Alignment alignment) {
            return switch (alignment) {
                case RIGHT -> Pos.CENTER_RIGHT;
                case CENTER -> Pos.CENTER;
                default -> Pos.CENTER_LEFT;
            };
        }

        /// Indicates the name (and version, if applicable) of the source application.
        @Override
        public void name(String name) {
            this.name = name;
        }

        /// Set the current row number. If the row exists, the cells will be added. If the row does not exist,
        /// this is a new row.  If there is a large gap in rows, all those blank rows should be created.
        @Override
        public void setRowNumber(int rowNumber) {
            while (rows.size() < rowNumber) {
                rows.add(new RowData());
            }
            currentRow = rows.get(rowNumber-1);
        }

        /// Add an empty cell.
        @Override
        public void emptyCell() {
            currentRow.add(CellData.EMPTY_CELL);
        }

        /// Add a cell with a number constant. `fmt` is the format string determined by the converter.
        @Override
        public void numberCell(String fmt, double value) {
            currentRow.add(new DoubleCellData(Pos.CENTER_RIGHT, fmt, value));
        }

        /// Add a cell with a string function and its current value.
        @Override
        public void stringFormulaCell(String string, SpreadsheetConverter.Alignment alignment, String expression) {
            currentRow.add(new SwappableCellData(showFormulasProperty,
                    new StringCellData(toPos(alignment), string),
                    new StringCellData(toPos(alignment), expression)));
        }

        /// Add a cell with a date value.
        @Override
        public void dateCell(DateTimeFormatter formatter, LocalDate date) {
            currentRow.add(new LocalDateCellData(Pos.CENTER_LEFT, formatter, date));
        }

        /// Add a cell with a date function and its current value.
        @Override
        public void dateFormulaCell(DateTimeFormatter formatter, LocalDate date, String expression) {
            currentRow.add(new SwappableCellData(showFormulasProperty,
                    new LocalDateCellData(Pos.CENTER_LEFT, formatter, date),
                    new StringCellData(Pos.CENTER_LEFT, expression)));
        }

        /// Add a cell with a number function and its current value.
        @Override
        public void numberFormulaCell(String fmt, double value, String expression) {
            currentRow.add(new SwappableCellData(showFormulasProperty,
                    new DoubleCellData(Pos.CENTER_RIGHT, fmt, value),
                    new StringCellData(Pos.CENTER_LEFT, expression)));
        }

        /// Add a cell with a string value.
        @Override
        public void stringCell(String string, SpreadsheetConverter.Alignment alignment) {
            currentRow.add(new StringCellData(toPos(alignment), string));
        }
    }
}
