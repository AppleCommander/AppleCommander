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
import javafx.scene.control.Label;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.FileTypeDescriptorConverter;
import org.applecommander.converter.FileTypeDescriptorConverter.FileTypeDescriptor;
import org.applecommander.filestore.FileEntry;
import org.applecommander.javafx.content.FileContentWindow;

public class FileTypeDescriptorView extends BaseGridView {
    private final FileTypeDescriptorConverter converter;

    public FileTypeDescriptorView(FileContentWindow parent) {
        FileEntry fileEntry = parent.getFileEntry();
        this.converter = ConverterRepository.getFileTypeDescriptor(fileEntry).orElseThrow();
        super(parent);
    }

    @Override
    public ButtonConfig getButtonConfig() {
        return new ButtonConfig("Types", "code.png");
    }

    @Override
    public void refresh() {
        this.gridPane.getChildren().clear();
        int row= 0;
        addRow(row++, "File Type", "Aux Type", "Flags", "Description");
        for (FileTypeDescriptor descriptor : converter.getFileTypeDescriptors()) {
            addRow(row++, descriptor);
        }
    }

    public void addRow(int row, String... values) {
        Node[] nodes = new Node[values.length];
        for (int i=0; i<values.length; i++) {
            nodes[i] = new Label(values[i]);
        }
        this.gridPane.addRow(row, nodes);
    }

    public void addRow(int row, FileTypeDescriptor descriptor) {
        String fileType = String.format("$%02X", descriptor.fileType());
        String auxType = String.format("$%04X", descriptor.auxType());
        String flags = String.format("$%04X", descriptor.flags());
        addRow(row, fileType, auxType, flags, descriptor.description());
    }
}
