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
import java.util.Locale;
import java.util.Optional;

/// Decode the NakedOS symbol table, and change it.
///
/// The table is two 4096-byte files, FSYMTBL1 (DF03) and FSYMTBL2 (DF04), holding 819
/// five-byte slots each; slot n is at offset 5n in both and stands for address $D000+5n.
/// FSYMTBL1 holds the value (little-endian), the link to the next slot whose value has the
/// same hash (as its $Dxxx address, 0 at the end), and the top byte of the 48-bit name;
/// FSYMTBL2 holds the name's low 40 bits. A slot whose value is 0 is free. The hash is the
/// value's two bytes exclusive-ored, low 7 bits. Super-Mon's own disk fills slots from 0
/// with one chain per hash, each new symbol linked from the end of its chain; changes here
/// keep that shape.
///
/// See:
/// * [Symbol table encoding](https://github.com/zellyn/diskii/blob/master/supermon/supermon.go)
public class NakedOSSymbolTable implements DatabaseConverter {
    /// The number of five-byte slots in each 4096-byte file.
    public static final int SLOTS = 819;
    /// The shortest and longest names the table holds.
    public static final int MIN_NAME_LENGTH = 3;
    public static final int MAX_NAME_LENGTH = 9;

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
        entries.clear();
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

    /// The first symbol with this name (case ignored), if there is one.
    public Optional<Entry> findEntry(String symbol) {
        return entries.stream().filter(e -> e.getSymbol().equalsIgnoreCase(symbol)).findFirst();
    }

    /// The hash that chains symbols together: the value's two bytes exclusive-ored, low 7 bits.
    public static int hash(int value) {
        return ((value & 0xff) ^ (value >> 8)) & 0x7f;
    }

    /// Encode a name as the table stores it: from the first character at the low end, a letter
    /// in 5 bits (A=1 to Z=26) and a digit in 6 (0-4 as 27-31, 5-9 as 59-63), at most 48 bits.
    /// Names are 3 to 9 letters and digits; lower case is taken as upper case.
    public static long encode(String symbol) {
        String name = symbol == null ? "" : symbol.toUpperCase(Locale.ROOT);
        if (name.length() < MIN_NAME_LENGTH || name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(String.format(
                "A Super-Mon symbol is %d to %d letters and digits: %s", MIN_NAME_LENGTH, MAX_NAME_LENGTH, symbol));
        }
        long encoding = 0;
        int bits = 0;
        for (char ch : name.toCharArray()) {
            if (ch >= 'A' && ch <= 'Z') {
                encoding |= (long) (ch - '@') << bits;
                bits += 5;
            }
            else if (ch >= '0' && ch <= '4') {
                encoding |= (long) (0x1b + ch - '0') << bits;
                bits += 6;
            }
            else if (ch >= '5' && ch <= '9') {
                encoding |= (long) (0x3b + ch - '5') << bits;
                bits += 6;
            }
            else {
                throw new IllegalArgumentException(
                    "A Super-Mon symbol has only letters A to Z and digits: " + symbol);
            }
        }
        if (bits > 48) {
            throw new IllegalArgumentException("Too many digits to fit a Super-Mon symbol: " + symbol);
        }
        return encoding;
    }

    /// Remove every symbol with this value, keeping the chains linked. Returns how many.
    public int remove(int value) {
        int removed = 0;
        for (int slot = 0; slot < SLOTS; slot++) {
            int offset = slot * 5;
            if (value == 0 || symtbl1.getUnsignedShort(offset) != value) continue;
            int link = symtbl1.getUnsignedShort(offset + 2);
            int address = 0xd000 + offset;
            for (int other = 0; other < SLOTS; other++) {
                if (other != slot && symtbl1.getUnsignedShort(other * 5) != 0
                        && symtbl1.getUnsignedShort(other * 5 + 2) == address) {
                    symtbl1.putUnsignedShort(other * 5 + 2, link);
                }
            }
            symtbl1.putBytes(offset, 0, 0, 0, 0, 0);
            symtbl2.putBytes(offset, 0, 0, 0, 0, 0);
            removed++;
        }
        if (removed > 0) readEntries();
        return removed;
    }

    /// Add a symbol in the first free slot, linked from the end of its hash chain. The name is
    /// checked with [#encode]; a name another value already has is refused.
    public void add(int value, String symbol) {
        long encoding = encode(symbol);
        if (value == 0) {
            throw new IllegalArgumentException("A Super-Mon symbol cannot have the value 0");
        }
        findEntry(symbol).ifPresent(e -> {
            throw new IllegalArgumentException(String.format(
                "%s is already the Super-Mon symbol for $%04X", e.getSymbol(), e.getValue()));
        });
        int free = -1;
        int tail = -1;
        for (int slot = 0; slot < SLOTS; slot++) {
            int slotValue = symtbl1.getUnsignedShort(slot * 5);
            if (slotValue == 0) {
                if (free < 0) free = slot;
            }
            else if (tail < 0 && hash(slotValue) == hash(value) && symtbl1.getUnsignedShort(slot * 5 + 2) == 0) {
                tail = slot;
            }
        }
        if (free < 0) {
            throw new IllegalStateException("The Super-Mon symbol table is full");
        }
        int offset = free * 5;
        symtbl1.putUnsignedShort(offset, value);
        symtbl1.putUnsignedShort(offset + 2, 0);
        symtbl1.putByte(offset + 4, (int) (encoding >> 40) & 0xff);
        for (int i = 0; i < 5; i++) {
            symtbl2.putByte(offset + i, (int) (encoding >> (8 * i)) & 0xff);
        }
        if (tail >= 0) {
            symtbl1.putUnsignedShort(tail * 5 + 2, 0xd000 + offset);
        }
        readEntries();
    }

    /// Give the first symbol with this value a new name, in its own slot (the value, and so
    /// its chain, do not change), or add one if the value has none. Other symbols with the
    /// same value are kept. A name another value already has is refused.
    public void rename(int value, String symbol) {
        long encoding = encode(symbol);
        findEntry(symbol).filter(e -> e.getValue() != value).ifPresent(e -> {
            throw new IllegalArgumentException(String.format(
                "%s is already the Super-Mon symbol for $%04X", e.getSymbol(), e.getValue()));
        });
        Optional<Entry> current = findEntry(value);
        if (current.isEmpty()) {
            add(value, symbol);
            return;
        }
        int offset = current.get().getAddress() - 0xd000;
        symtbl1.putByte(offset + 4, (int) (encoding >> 40) & 0xff);
        for (int i = 0; i < 5; i++) {
            symtbl2.putByte(offset + i, (int) (encoding >> (8 * i)) & 0xff);
        }
        readEntries();
    }

    /// The two files' bytes as they are now: FSYMTBL1 (DF03).
    public DataBuffer getSymtbl1() {
        return symtbl1;
    }
    /// The two files' bytes as they are now: FSYMTBL2 (DF04).
    public DataBuffer getSymtbl2() {
        return symtbl2;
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
