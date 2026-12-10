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
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseEvent;
import org.applecommander.converter.SpreadsheetConverter;
import org.applecommander.javafx.content.FileContentView;
import org.applecommander.javafx.content.FileContentWindow;

import java.util.ArrayList;
import java.util.List;

/// Basic spreadsheet view.
///
/// See: [Stack Overflow](https://stackoverflow.com/questions/28498921/tableview-attempting-to-make-it-behave-like-excel)
public abstract class BaseSpreadsheetView implements FileContentView {
    protected final FileContentWindow parent;
    private final TableView<RowData> tableView;
    private final ObservableList<RowData> data = FXCollections.observableArrayList();

    public BaseSpreadsheetView(FileContentWindow parent) {
        this.parent = parent;
        this.tableView = new TableView<>();
        this.tableView.setEditable(false);
        this.tableView.getStyleClass().add("dense");
        this.tableView.setItems(data);
        this.tableView.getSelectionModel().setCellSelectionEnabled(true);
        this.tableView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        parent.fontSizeProperty().addListener((_, _, _) -> {
            refresh();
        });
        refresh();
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

    /// Perform a copy of the contents to the clipboard.
    @Override
    public void copy() {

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
}
