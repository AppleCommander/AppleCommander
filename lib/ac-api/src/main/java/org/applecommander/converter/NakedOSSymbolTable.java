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

import org.applecommander.exception.InvalidFormatException;
import org.applecommander.filestore.FileEntry;
import org.applecommander.os.nakedos.NakedOSFileEntry;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/// Decode the NakedOS symbol table.
///
/// See:
/// * [Symbol table encoding](https://github.com/zellyn/diskii/blob/master/supermon/supermon.go)
public class NakedOSSymbolTable implements DatabaseConverter {
    private final DataBuffer symtbl1;
    private final DataBuffer symtbl2;
    private final List<Entry> entries = new ArrayList<>();

    /// Create a symbol table converter that manages the symbol table files for NakedOS.
    /// This is a little awkward in that the symbol table is _two_ files, so we try to use
    /// what we're given and then supplement it.
    public NakedOSSymbolTable(FileEntry fileEntry) {
        DataBuffer df03 = null;
        DataBuffer df04 = null;
        if (fileEntry instanceof NakedOSFileEntry file) {
            if (file.getFileNumber() == 3) {
                df03 = file.getDataFork();
                df04 = file.getFileStore().getRootDirectory()
                        .getTypedFiles(NakedOSFileEntry.class).stream()
                        .filter(e -> e.getFileNumber() == 4)
                        .findFirst()
                        .map(NakedOSFileEntry::getDataFork)
                        .orElse(null);
            }
            else if (file.getFileNumber() == 4) {
                df03 = file.getFileStore().getRootDirectory()
                        .getTypedFiles(NakedOSFileEntry.class).stream()
                        .filter(e -> e.getFileNumber() == 3)
                        .findFirst()
                        .map(NakedOSFileEntry::getDataFork)
                        .orElse(null);
                df04 = file.getDataFork();
            }
        }
        this(df03, df04);
    }
    /// Create the symbol table converter given the pair of symbol table files.
    /// Note that this method performs a quick check on the likelihood of this being
    /// valid symbol tables. (Must be present and file size must be expected size.)
    public NakedOSSymbolTable(DataBuffer symtbl1, DataBuffer symtbl2) {
        if (symtbl1 == null || symtbl2 == null) {
            throw new InvalidFormatException();
        }
        else if (symtbl1.limit() != 0x1000 && symtbl2.limit() != 0x1000) {
            throw new InvalidFormatException();
        }
        this.symtbl1 = symtbl1;
        this.symtbl2 = symtbl2;
        readEntries();
    }

    private void readEntries() {
        symtbl1.position(0);
        symtbl2.position(0);
        while (symtbl1.position() + 5 < 0x1000) {
            int address = 0xd000 + symtbl1.position();
            DataBuffer sym1 = symtbl1.readBuffer(5);
            DataBuffer sym2 = symtbl2.readBuffer(5);
            Entry entry = new Entry(address, sym1, sym2);
            if (entry.getValue() == 0) continue;
            this.entries.add(entry);
        }
    }

    public Optional<Entry> findEntry(int value) {
        return entries.stream().filter(e -> e.getValue() == value).findFirst();
    }

    /// Express the symbol table as if it were a Database. Useful for viewers.
    @Override
    public void convert(EventHandler handler) {
        handler.name("NakedOS Symbol Table");
        handler.headers(List.of(
            new ColumnHeader("Address", Alignment.CENTER),
            new ColumnHeader("Value", Alignment.CENTER),
                new ColumnHeader("Hash", Alignment.CENTER),
            new ColumnHeader("Link", Alignment.CENTER),
            new ColumnHeader("Symbol", Alignment.LEFT)
        ));
        entries.forEach(entry -> {
            RowHandler row = handler.newRow();
            row.integerValue("$%04X", entry.getAddress());
            row.integerValue("$%04X", entry.getValue());
            row.integerValue("$%02X", entry.getHash());
            row.integerValue("$%04X", entry.getLink());
            row.stringValue(entry.getSymbol());
        });
    }

    public static class Entry {
        private final int address;
        private final int value;
        private final int link;
        private final String symbol;

        public Entry(int address, DataBuffer sym1, DataBuffer sym2) {
            assert sym1.limit() == 5 && sym2.limit() == 5;
            this.address = address;
            this.value = sym1.readUnsignedShort();
            this.link = sym1.readUnsignedShort();

            long extra = sym1.readUnsignedByte();
            long byte1 = sym2.readUnsignedByte();
            long byte2 = sym2.readUnsignedByte();
            long byte3 = sym2.readUnsignedByte();
            long byte4 = sym2.readUnsignedByte();
            long byte5 = sym2.readUnsignedByte();
            long encoding = byte1 | (byte2 << 8) | (byte3 << 16) | (byte4 << 24) | (byte5 << 32) | extra << 40;

            StringBuilder sb = new StringBuilder();
            while (encoding != 0) {
                int value = (int)(encoding & 0x1f);
                // Character encoding is 5 bits, only A-Z and only uppercase.
                if (value < 27) {
                    sb.append((char)('@' + value));
                    encoding >>= 5;
                    continue;
                }
                // Digit encoding is 6 bits.
                if ((encoding & 0x20) == 0) {
                    sb.append((char)('0' + value - 0x1b));
                }
                else {
                    sb.append((char)('5' + value - 0x1b));
                }
                encoding >>= 6;
            }
            this.symbol = sb.toString();
        }

        public int getAddress() {
            return address;
        }
        public int getValue() {
            return value;
        }
        public int getHash() {
            return (value & 0xff) ^ (value >> 8);
        }
        public int getLink() {
            return link;
        }
        public String getSymbol() {
            return symbol;
        }
    }
}
