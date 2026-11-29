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

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import org.applecommander.javafx.content.FileContentView;
import org.applecommander.javafx.content.FileContentWindow;

public abstract class BaseGridView implements FileContentView {
    protected final FileContentWindow parent;
    protected final ScrollPane scrollPane;
    protected final GridPane gridPane;

    public BaseGridView(FileContentWindow parent) {
        this.parent = parent;
        this.gridPane = new GridPane();
        this.gridPane.setStyle("-fx-font-size: " + parent.fontSizeProperty().getValue() + ";");
        this.gridPane.setPadding(new Insets(10));
        this.gridPane.setHgap(6);
        this.gridPane.setVgap(6);
        this.scrollPane = new ScrollPane(gridPane);
        parent.fontSizeProperty().addListener((_, _, newValue) -> {
            this.gridPane.setStyle("-fx-font-size: " + newValue + ";");
        });
        refresh();
    }

    public abstract void refresh();

    @Override
    public Node getViewNode() {
        return scrollPane;
    }

    @Override
    public void copy() {
        StringBuilder sb = new StringBuilder();
        int currentRow = -1;
        boolean firstColumn = true;
        for (Node node : gridPane.getChildren()) {
            int row = GridPane.getRowIndex(node);
            if (row != currentRow) {
                if (currentRow != -1) {
                    sb.append("\n");
                }
                currentRow = row;
                firstColumn = true;
            }
            if (!firstColumn) {
                sb.append("\t");
            }
            firstColumn = false;
            if (node instanceof Labeled labeled) {
                sb.append(labeled.getText());
            }
        }
        sb.append("\n");

        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString());
        clipboard.setContent(content);
    }
}
