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

import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import org.applecommander.javafx.content.FileContentView;
import org.applecommander.javafx.content.FileContentWindow;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;

public abstract class PlainTextView implements FileContentView {
    protected final FileContentWindow parent;
    private final VirtualizedScrollPane<CodeArea> scrollPane;
    private final CodeArea codeArea;

    public PlainTextView(FileContentWindow parent) {
        this.parent = parent;
        this.codeArea = new CodeArea();
        this.codeArea.autosize();
        this.codeArea.setEditable(false);
        this.codeArea.setWrapText(true);
        this.scrollPane = new VirtualizedScrollPane<>(codeArea);
        this.scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);

        MenuItem copySelection = new MenuItem("Copy selection");
        copySelection.setOnAction(_ -> this.codeArea.copy());
        ContextMenu contextMenu = new ContextMenu();
        contextMenu.getItems().add(copySelection);
        this.codeArea.setContextMenu(contextMenu);

        parent.fontSizeProperty().addListener((_, _, newValue) -> {
            final String style = String.format("-fx-font: %1.0f monospace;", parent.fontSizeProperty().getValue());
            this.codeArea.setStyle(style);
        });
    }

    /// Replace the entirety of the viewer with this text.
    public void setText(String text) {
        int before = this.codeArea.getCaretPosition();
        this.codeArea.clear();
        this.codeArea.appendText(text);
        this.codeArea.moveTo(before);
        this.codeArea.requestFollowCaret();
    }

    /// Enable text wrapping.
    public void setWrapText(boolean wordWrap) {
        this.codeArea.setWrapText(wordWrap);
    }

    /// Return the primary graphical `Node` representing the contents.
    @Override
    public Node getViewNode() {
        return scrollPane;
    }

    /// Perform a copy of the contents to the clipboard.
    @Override
    public void copy() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(codeArea.getText());
        clipboard.setContent(content);
    }
}
