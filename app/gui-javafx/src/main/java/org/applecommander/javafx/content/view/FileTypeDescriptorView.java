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

import javafx.geometry.Pos;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.FileTypeDescriptorConverter;
import org.applecommander.filestore.FileEntry;
import org.applecommander.javafx.content.FileContentWindow;

import java.util.ArrayList;
import java.util.List;

public class FileTypeDescriptorView extends BaseTableView {
    public FileTypeDescriptorView(FileContentWindow parent) {
        FileEntry fileEntry = parent.getFileEntry();
        FileTypeDescriptorConverter converter = ConverterRepository.getFileTypeDescriptor(fileEntry).orElseThrow();
        super(parent);

        setHeaders(List.of("File Type", "Aux Type", "Flags", "Description"));
        List<RowData> rows = new ArrayList<>();
        converter.getFileTypeDescriptors().forEach(descriptor -> {
            RowData row = new RowData();
            row.add(new IntegerCellData(Pos.CENTER, "$%02X", descriptor.fileType()));
            row.add(new IntegerCellData(Pos.CENTER, "$%04X", descriptor.auxType()));
            row.add(new IntegerCellData(Pos.CENTER, "$%04X", descriptor.flags()));
            row.add(new StringCellData(Pos.CENTER, descriptor.description()));
            rows.add(row);
        });
        setData(rows);
        refresh();
    }

    @Override
    public ButtonConfig getButtonConfig() {
        return new ButtonConfig("Types", "code.png");
    }
}
