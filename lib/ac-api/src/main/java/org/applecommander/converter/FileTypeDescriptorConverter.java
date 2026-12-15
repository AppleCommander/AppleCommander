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
package org.applecommander.converter;

import org.applecommander.filestore.FileEntry;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/// The `FileTypeDescriptorConverter` is a converter that both operates as a distinct converter
/// type and which operates as a generic database converter. Depending on needs, it may be used
/// by either or both mechanisms.
public class FileTypeDescriptorConverter implements DatabaseConverter {
    private final DataBuffer data;

    public FileTypeDescriptorConverter(FileEntry fileEntry) {
        this.data = fileEntry.getDataFork();
    }
    public FileTypeDescriptorConverter(DataBuffer data) {
        this.data = data;
    }

    public List<FileTypeDescriptor> getFileTypeDescriptors() {
        List<FileTypeDescriptor> list = new ArrayList<>();
        // Header
        data.position(0);
        DataBuffer header = data.readBuffer(12);
        int numEntries = header.getUnsignedShort(4);
        int indexRecordSize = header.getUnsignedShort(8);
        int offsetToIndex = header.getUnsignedShort(10);
        // Index entries
        data.position(offsetToIndex);
        DataBuffer indexes = data.readBuffer(numEntries * indexRecordSize);
        while (indexes.hasRemaining()) {
            DataBuffer index = indexes.readBuffer(indexRecordSize);
            int fileType = index.readUnsignedShort();
            int auxType = index.readInt();
            int flag = index.readUnsignedShort();
            int offset = index.readUnsignedShort();
            String description = data.getPascalString(offset);
            list.add(new FileTypeDescriptor(fileType, auxType, flag, description));
        }
        return list;
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler handler) {
        // Read the version details
        data.position(0);
        int major = data.readUnsignedByte();
        int minor = data.readUnsignedByte();
        handler.name(String.format("File Type Descriptor v%d.%02x", major, minor));
        // Relay the database structures
        handler.headers(List.of(
                new ColumnHeader("File Type", Alignment.CENTER),
                new ColumnHeader("Aux. Type", Alignment.CENTER),
                new ColumnHeader("Flag", Alignment.CENTER),
                new ColumnHeader("Description", Alignment.LEFT)));
        getFileTypeDescriptors().forEach(descriptor -> {
            RowHandler row = handler.newRow();
            row.integerValue("$%02X", descriptor.fileType());
            row.integerValue("$%04X", descriptor.auxType());
            row.integerValue("$%04X", descriptor.flags());
            row.stringValue(descriptor.description());
        });
    }

    /// An entry of the File Type Descriptor (FTD) file.
    public record FileTypeDescriptor(int fileType, int auxType, int flags, String description) {
        /// Default sort order of fileType, auxType, description, and then flags.
        public static final Comparator<FileTypeDescriptor> COMPARATOR = Comparator.comparing(FileTypeDescriptor::fileType)
                .thenComparing(FileTypeDescriptor::auxType)
                .thenComparing(FileTypeDescriptor::description)
                .thenComparing(FileTypeDescriptor::flags);
    }
}
