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

import com.webcodepro.applecommander.util.AppleUtil;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import org.applecommander.javafx.content.FileContentView;
import org.applecommander.javafx.content.FileContentWindow;
import org.applecommander.resource.ResourceFork;

public class ResourceView implements FileContentView {
    private final FileContentWindow parent;
    private final ScrollPane scrollPane;
    private final VBox vbox;

    public ResourceView(FileContentWindow parent) {
        this.parent = parent;

        this.vbox = new VBox();
        this.vbox.setPadding(new Insets(10));
        this.scrollPane = new ScrollPane(vbox);

        parent.getFileEntry().getResourceFork().ifPresent(data -> {
            ResourceFork rsrc = ResourceFork.read(data);
            rsrc.getResourceReferences().forEach(resRef -> {
                String title = String.format("Type: $%04X, ID: $%08X", resRef.resType(), resRef.resID());
                if (resRef.getInfo() != null) {
                    ResourceFork.ResourceInfo info = resRef.getInfo();
                    title += String.format(" ('%s'; %s)", info.name(), info.description());
                }
                Label text = new Label(AppleUtil.getHexDump(resRef.resOffset(), rsrc.get(resRef).asBytes()));
                TitledPane titledPane = new TitledPane(title, text);
                titledPane.setExpanded(false);
                vbox.getChildren().add(titledPane);
            });
        });
        parent.fontSizeProperty().addListener((_, _, _) -> refresh());
        refresh();
    }

    public void refresh() {
        Font monospace = Font.font("monospace", parent.fontSizeProperty().getValue());
        Font system = Font.font("system", parent.fontSizeProperty().getValue());
        this.vbox.getChildren().forEach(node -> {
            if (node instanceof TitledPane pane) {
                pane.setFont(system);
                if (pane.getContent() instanceof Labeled labeled) {
                    labeled.setFont(monospace);
                }
            }
        });
    }

    /// Return the primary graphical `Node` representing the contents.
    @Override
    public Node getViewNode() {
        return scrollPane;
    }

    /// Get the toggle button configuration. The `FileContentWindow` will set up the toolbar
    /// with this button. When the button is clicked, the view will be displayed.
    @Override
    public ButtonConfig getButtonConfig() {
        return new ButtonConfig("RSRC", "resource-viewer.png");
    }

    /// Perform a copy of the contents to the clipboard.
    @Override
    public void copy() {
        StringBuilder sb = new StringBuilder();
        this.vbox.getChildren().forEach(node -> {
            if (node instanceof TitledPane pane) {
                sb.append(pane.getText());
                sb.append("\n");
                if (pane.getContent() instanceof Labeled labeled) {
                    sb.append(labeled.getText());
                    sb.append("\n");
                }
            }
        });

        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString());
        clipboard.setContent(content);
    }
}
