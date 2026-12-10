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
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.SpreadsheetConverter;
import org.applecommander.filestore.FileEntry;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.content.FileContentView;
import org.applecommander.javafx.content.FileContentWindow;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/// Basic spreadsheet view.
///
/// See: [Stack Overflow](https://stackoverflow.com/questions/28498921/tableview-attempting-to-make-it-behave-like-excel)
public class BaseSpreadsheetView implements FileContentView {
    private final FileContentWindow parent;
    private final String fileTypeText;
    private final TableView<RowData> tableView;
    private final ToolBar toolBar;
    private final ObservableList<RowData> data = FXCollections.observableArrayList();
    private final String versionInformation;

    public BaseSpreadsheetView(FileContentWindow parent) {
        this.parent = parent;
        FileEntry fileEntry = parent.getFileEntry();
        SpreadsheetConverter converter = ConverterRepository.getSpreadsheet(fileEntry).orElseThrow();
        this.fileTypeText = fileEntry.getProdosAttributes().fileTypeText();

        this.tableView = new TableView<>();
        this.tableView.setEditable(false);
        this.tableView.getStyleClass().add("dense");

        ToggleButton showFormulasButton = FxUtils.createOnOffButton("view-formulas.png", "view-formulas.png",
                "Fns", _ -> this.tableView.refresh());
        this.toolBar = new ToolBar(showFormulasButton);

        String versionInformation = "";
        try {
            SpreadsheetEventHandler handler = new SpreadsheetEventHandler(showFormulasButton.selectedProperty());
            converter.convert(handler);
            data.setAll(handler.getRowData());
            versionInformation = handler.getName();
        } catch (Throwable t) {
            FxUtils.showErrorDialog("Error converting spreadsheet", t);
        }
        this.versionInformation = versionInformation;

        TableColumn<RowData, String> rowNumbers = new TableColumn<>("");
        rowNumbers.setSortable(false);
        rowNumbers.setReorderable(false);
        rowNumbers.setResizable(false);
        rowNumbers.setMinWidth(48);
        rowNumbers.setMaxWidth(48);
        rowNumbers.setStyle("-fx-alignment: CENTER-RIGHT;");
        rowNumbers.setCellValueFactory(_ -> new ReadOnlyStringWrapper(""));
        rowNumbers.setCellFactory(_ -> new TableCell<>() {
            {
                getStyleClass().add("row-header-cell");
            }
            @Override
            protected void updateItem(String ignored, boolean empty) {
                super.updateItem(ignored, empty);
                setText(empty ? null : Integer.toString(getIndex() + 1));
            }
        });
        this.tableView.getColumns().add(rowNumbers);

        final int maxCols = data.stream().mapToInt(RowData::size).max().orElse(1);
        for (int col = 0; col < maxCols; col++) {
            String title = toColumnHeader(col);
            TableColumn<RowData,String> column = new TableColumn<>(title);
            column.getStyleClass().add("centered");
            final int columnNumber = col;
            column.setCellFactory(_ -> new TableCell<>() {
                {
                    setOnDragDetected(new DragDetectedEventHandler(this));
                }
                @Override
                protected void updateItem(String ignored, boolean empty) {
                    super.updateItem(ignored, empty);
                    if (empty) {
                        setText(null);
                    } else {
                        RowData rowData = getTableRow().getItem();
                        CellData cellData = rowData.get(columnNumber);
                        setText(cellData.getValue());
                        setAlignment(cellData.getAlignment());
                    }
                }
            });
            this.tableView.getColumns().add(column);
        }

        this.tableView.setItems(data);
        this.tableView.getSelectionModel().setCellSelectionEnabled(true);
        this.tableView.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);

        parent.fontSizeProperty().addListener((_, _, newValue) -> {
            updateFontSize();
        });
        updateFontSize();
    }

    public void updateFontSize() {
        this.tableView.setStyle(String.format("-fx-font: %1.0f system-ui;", parent.fontSizeProperty().getValue()));
    }

    public static class DragDetectedEventHandler implements EventHandler<MouseEvent> {
        TableCell<RowData, String> tableCell;

        public DragDetectedEventHandler(TableCell<RowData, String> tableCell) {
            this.tableCell = tableCell;
        }

        @Override
        public void handle(final MouseEvent event) {
            tableCell.startFullDrag();
        }
    }

    /// Return the primary graphical `Node` representing the contents.
    @Override
    public Node getViewNode() {
        return tableView;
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

    /// Perform a copy of the contents to the clipboard.
    @Override
    public void copy() {

    }

    /// Additional text for the status bar.
    @Override
    public String getStatusText() {
        return this.versionInformation;
    }

    public String toColumnHeader(int column) {
        int pos1 = column / 26;
        int pos2 = column % 26;
        StringBuilder sb = new StringBuilder();
        if (pos1 > 0) {
            sb.append((char)('A' + pos1));
        }
        sb.append((char)('A' + pos2));
        return sb.toString();
    }

    public static class RowData {
        private final List<CellData> cells = new ArrayList<>();

        public void add(CellData cell) {
            cells.add(cell);
        }
        public int size() {
            return cells.size();
        }

        public CellData get(int column) {
            if (column < cells.size()) {
                return cells.get(column);
            }
            return CellData.EMPTY_CELL;
        }
    }

    public static class CellData {
        public static final CellData EMPTY_CELL = new CellData(null, SpreadsheetConverter.Alignment.DEFAULT);

        private final BooleanProperty showFormulasProperty;
        private final Pos alignment;
        private final String[] values;

        public CellData(BooleanProperty showFormulasProperty, SpreadsheetConverter.Alignment alignment, String... value) {
            this.showFormulasProperty = showFormulasProperty;
            this.alignment = switch (alignment) {
                case CENTER -> Pos.CENTER;
                case RIGHT -> Pos.CENTER_RIGHT;
                default -> Pos.CENTER_LEFT;
            };
            this.values = value;
        }

        public Pos getAlignment() {
            return alignment;
        }

        public String getValue() {
            switch (values.length) {
                case 0 -> {
                    return "";
                }
                case 2 -> {
                    return showFormulasProperty.getValue() ? "=" + values[1] : values[0];
                }
                default -> {
                    return values[0];
                }
            }
        }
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
            currentRow.add(new CellData(showFormulasProperty, SpreadsheetConverter.Alignment.DEFAULT, String.format(fmt, value)));
        }

        /// Add a cell with a string function and its current value.
        @Override
        public void stringFormulaCell(String string, SpreadsheetConverter.Alignment alignment, String expression) {
            currentRow.add(new CellData(showFormulasProperty, alignment, string, expression));
        }

        /// Add a cell with a date value.
        @Override
        public void dateCell(DateTimeFormatter formatter, LocalDate date) {
            currentRow.add(new CellData(showFormulasProperty, SpreadsheetConverter.Alignment.DEFAULT, formatter.format(date)));
        }

        /// Add a cell with a date function and its current value.
        @Override
        public void dateFormulaCell(DateTimeFormatter formatter, LocalDate date, String expression) {
            currentRow.add(new CellData(showFormulasProperty, SpreadsheetConverter.Alignment.DEFAULT, formatter.format(date), expression));
        }

        /// Add a cell with a number function and its current value.
        @Override
        public void numberFormulaCell(String fmt, double value, String expression) {
            currentRow.add(new CellData(showFormulasProperty, SpreadsheetConverter.Alignment.DEFAULT, String.format(fmt, value), expression));
        }

        /// Add a cell with a string value.
        @Override
        public void stringCell(String string, SpreadsheetConverter.Alignment alignment) {
            currentRow.add(new CellData(showFormulasProperty, alignment, string));
        }
    }
}
