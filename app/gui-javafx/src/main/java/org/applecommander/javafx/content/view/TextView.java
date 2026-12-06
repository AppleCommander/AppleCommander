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
import javafx.scene.control.ToggleButton;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.TextConverter;
import org.applecommander.filestore.FileEntry;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.content.FileContentWindow;

import java.util.Optional;

/// Provides a simple viewer for text file types. It uses the given `TextConverter`.
public class TextView extends PlainTextView {
    private final ToggleButton textWrapButton;

    public TextView(FileContentWindow parent) {
        super(parent);
        this.textWrapButton = FxUtils.createOnOffButton("text-wrap-off.png", "text-wrap-on.png", "Wrap", e -> {
            toggleTextWrap();
        });

        FileEntry fileEntry = parent.getFileEntry();
        TextConverter textConverter = ConverterRepository.getTextConverter(fileEntry.getContentType()).orElseThrow();
        setWrapText(true);
        setText(textConverter.read(fileEntry));
    }

    /// Toggle the text wrap on and off.
    public void toggleTextWrap() {
        setWrapText(this.textWrapButton.isSelected());
    }

    /// Get the toggle button configuration. The `FileContentWindow` will set up the toolbar
    /// with this button. When the button is clicked, the view will be displayed.
    @Override
    public ButtonConfig getButtonConfig() {
        return new ButtonConfig("Text", "view-text.png");
    }

    /// Provide any additional toolbar items. Note that a single button can be returned
    /// with as a `Button` but multiple buttons should be in an `HBox` or similar
    /// container.
    @Override
    public Optional<Node> getAdditionalToolbarButtons() {
        return Optional.of(textWrapButton);
    }
}
