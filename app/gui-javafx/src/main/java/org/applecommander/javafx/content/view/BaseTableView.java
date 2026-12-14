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
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.content.FileContentView;
import org.applecommander.javafx.content.FileContentWindow;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/// Basic spreadsheet view.
///
/// See: [Stack Overflow](https://stackoverflow.com/questions/28498921/tableview-attempting-to-make-it-behave-like-excel)
public abstract class BaseTableView implements FileContentView {
    protected final FileContentWindow parent;
    private final VBox content;
    private final TextField textField;
    private final BooleanProperty controlBarVisibleProperty = new SimpleBooleanProperty(false);
    private final ToggleButton toggleSearchBarButton;
    private final ToolBar controlBar;
    private final TableView<RowData> tableView;
    private final ObservableList<RowData> data = FXCollections.observableArrayList();
    private final FilteredList<RowData> filteredData = new FilteredList<>(data);
    private final List<String> columnHeaders = new ArrayList<>();

    public BaseTableView(FileContentWindow parent) {
        this.parent = parent;
        this.tableView = new TableView<>();
        this.tableView.setEditable(false);
        this.tableView.getStyleClass().add("dense");
        this.tableView.setItems(filteredData);
        this.tableView.getSelectionModel().setCellSelectionEnabled(true);
        this.tableView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        Label label = new Label("Filter: ");
        this.textField = new TextField();
        this.textField.setOnKeyTyped(this::applyFilter);      // filter text
        this.controlBar = new ToolBar(label, textField);
        this.controlBar.visibleProperty().bind(controlBarVisibleProperty);
        this.controlBar.managedProperty().bind(controlBarVisibleProperty);
        HBox.setHgrow(textField, Priority.ALWAYS);
        hideControlBar();

        this.toggleSearchBarButton = FxUtils.createOnOffButton("search.png", "search.png", "Search", e -> {});
        this.toggleSearchBarButton.selectedProperty().addListener((_, _, newValue) -> {
            if (newValue) {
                showControlBar();
            }
            else {
                hideControlBar();
            }
        });
        this.controlBarVisibleProperty.addListener((_, _, newValue) -> {
            toggleSearchBarButton.setSelected(newValue);
        });

        this.content = new VBox(controlBar, tableView);
        VBox.setVgrow(tableView, Priority.ALWAYS);
        this.content.setOnKeyPressed(this::applyFilter);    // Ctrl+F

        parent.fontSizeProperty().addListener((_, _, _) -> {
            refresh();
        });
    }

    public ToggleButton getToggleSearchBarButton() {
        return toggleSearchBarButton;
    }

    public void hideControlBar() {
        this.controlBarVisibleProperty.setValue(false);
        this.filteredData.setPredicate(null);
        this.tableView.requestFocus();
    }

    public void showControlBar() {
        this.controlBarVisibleProperty.setValue(true);
        //this.controlBar.requestFocus();
        this.textField.requestFocus();
    }

    public void applyFilter(KeyEvent event) {
        if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
            if (this.controlBarVisibleProperty.getValue()) {
                hideControlBar();
            }
            else {
                showControlBar();
            }
        }
        else if (this.controlBarVisibleProperty.getValue()) {
            this.filteredData.setPredicate(row -> {
                final String match = this.textField.getText().toLowerCase();
                for (CellData cell : row.cells) {
                    if (cell.getText().toLowerCase().contains(match)) {
                        return true;
                    }
                }
                return false;
            });
        }
        else {
            this.filteredData.setPredicate(null);
        }
    }

    public void refresh() {
        this.tableView.setStyle(String.format("-fx-font: %1.0f system-ui;", parent.fontSizeProperty().getValue()));
        this.tableView.refresh();
    }

    public void setData(List<RowData> data) {
        this.data.clear();
        this.data.addAll(data);
        this.tableView.getColumns().clear();
        addRowNumbers();
        addDataColumns();
    }

    public void setHeaders(List<String> headers) {
        this.columnHeaders.clear();
        this.columnHeaders.addAll(headers);
    }

    public void addRowNumbers() {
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
    }

    public void addDataColumns() {
        final int maxCols = data.stream().mapToInt(RowData::size).max().orElse(1);
        for (int col = 0; col < maxCols; col++) {
            String title = toColumnHeader(col);
            if (col < columnHeaders.size()) {
                title = columnHeaders.get(col);
            }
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
                        setText(cellData.getText());
                        setAlignment(cellData.getAlignment());
                    }
                }
            });
            this.tableView.getColumns().add(column);
        }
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
        return content;
    }

    /// Perform a copy of the contents as tab-delimited to the clipboard.
    @Override
    public void copy() {
        StringBuilder sb = new StringBuilder();
        if (!columnHeaders.isEmpty()) {
            sb.append(columnHeaders.stream().map(text -> '"' + text + '"').collect(Collectors.joining("\t")));
        }
        for (RowData rowData : data) {
            boolean first = true;
            for (CellData cellData : rowData.cells) {
                if (!first) {
                    sb.append("\t");
                }
                if (cellData.getValue() instanceof Integer i) {
                    sb.append(i);
                }
                else {
                    sb.append(cellData.getText());
                }
                first = false;
            }
        }

        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString());
        clipboard.setContent(content);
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

    /// Represents a single row in the table.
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

    /// Represents a generic cell. Use `EMPTY_CELL` for blank cells.
    public interface CellData {
        Pos getAlignment();
        String getText();
        default Object getValue() {
            return getText();
        }

        CellData EMPTY_CELL = new CellData() {
            @Override
            public Pos getAlignment() {
                return Pos.CENTER_LEFT;
            }
            @Override
            public String getText() {
                return "";
            }
        };
    }

    /// Represents a double cell.
    public static class DoubleCellData implements CellData {
        private final Pos alignment;
        private final String fmt;
        private final double value;

        public DoubleCellData(Pos alignment, String fmt, double value) {
            this.alignment = alignment;
            this.fmt = fmt;
            this.value = value;
        }
        @Override
        public Pos getAlignment() {
            return alignment;
        }
        @Override
        public String getText() {
            return String.format(fmt, value);
        }
        @Override
        public Object getValue() {
            return value;
        }
    }

    /// Represents an integer cell.
    public static class IntegerCellData implements CellData {
        private final Pos alignment;
        private final String fmt;
        private final int value;

        public IntegerCellData(Pos alignment, String fmt, int value) {
            this.alignment = alignment;
            this.fmt = fmt;
            this.value = value;
        }
        @Override
        public Pos getAlignment() {
            return alignment;
        }
        @Override
        public String getText() {
            return String.format(fmt, value);
        }
        @Override
        public Object getValue() {
            return value;
        }
    }

    /// Represents a string (label) cell.
    public static class StringCellData implements CellData {
        private final Pos alignment;
        private final String value;

        public StringCellData(Pos alignment, String value) {
            this.alignment = alignment;
            this.value = value;
        }
        @Override
        public Pos getAlignment() {
            return alignment;
        }
        @Override
        public String getText() {
            return value;
        }
    }

    /// Represents a formatted date cell.
    public static class LocalDateCellData implements CellData {
        private final Pos alignment;
        private final DateTimeFormatter formatter;
        private final LocalDate value;

        public LocalDateCellData(Pos alignment, DateTimeFormatter formatter, LocalDate value) {
            this.alignment = alignment;
            this.formatter = formatter;
            this.value = value;
        }
        @Override
        public Pos getAlignment() {
            return alignment;
        }
        @Override
        public String getText() {
            return formatter.format(value);
        }
        @Override
        public Object getValue() {
            return value;
        }
    }

    /// Represents a formatted time cell.
    public static class LocalTimeCellData implements CellData {
        private final Pos alignment;
        private final DateTimeFormatter formatter;
        private final LocalTime value;

        public LocalTimeCellData(Pos alignment, DateTimeFormatter formatter, LocalTime value) {
            this.alignment = alignment;
            this.formatter = formatter;
            this.value = value;
        }
        @Override
        public Pos getAlignment() {
            return alignment;
        }
        @Override
        public String getText() {
            return formatter.format(value);
        }
        @Override
        public Object getValue() {
            return value;
        }
    }

    /// Represents a data cell with primary and secondary values that can be toggled by the boolean property.
    public static class SwappableCellData implements CellData {
        private final BooleanProperty secondaryProperty;
        private final CellData primaryCell;
        private final CellData secondaryCell;

        public SwappableCellData(BooleanProperty secondaryProperty, CellData primaryCell, CellData secondaryCell) {
            this.secondaryProperty = secondaryProperty;
            this.primaryCell = primaryCell;
            this.secondaryCell = secondaryCell;
        }
        @Override
        public Pos getAlignment() {
            return secondaryProperty.get() ? secondaryCell.getAlignment() : primaryCell.getAlignment();
        }
        @Override
        public String getText() {
            return secondaryProperty.get() ? secondaryCell.getText() : primaryCell.getText();
        }
        @Override
        public Object getValue() {
            return secondaryProperty.get() ? secondaryCell.getValue() : primaryCell.getValue();
        }
    }
}
