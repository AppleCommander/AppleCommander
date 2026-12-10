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
import org.applecommander.resource.FontFamily;
import org.applecommander.util.DataBuffer;

import java.util.Map;
import java.util.function.Predicate;

public class WordPerfectConverter implements WordProcessorConverter {
    private static final Map<Integer,Integer> IGNORED_COMMANDS = Map.ofEntries(
            Map.entry(0xc0, 6),     // Margin reset
            Map.entry(0xc1, 4),     // Spacing reset
            Map.entry(0xc2, 3),     // Left margin release
            Map.entry(0xc5, 6),     // Reset hyphenation zone (hotzone)
            Map.entry(0xc6, 4),     // Set page number position
            Map.entry(0xc8, 8),     // Set page number column positions
            Map.entry(0xc9, 42),    // Set tabs
            Map.entry(0xca, 3),     // Conditional end of page
            Map.entry(0xcc, 4),     // Set temporary margin (indent)
            Map.entry(0xcd, 3),     // End of temporary margin
            Map.entry(0xce, 4),     // Set top margin
            Map.entry(0xcf, 3),     // Suppress page characteristics
            Map.entry(0xd0, 6),     // Set form length
            Map.entry(0xd3, 4),     // Set footnote number
            Map.entry(0xd5, 4),     // Set lines per inch
            Map.entry(0xd6, 4),     // Set extended tabs
            Map.entry(0xd8, 4),     // Set alignment character
            Map.entry(0xd9, 4),     // Set left margin release
            Map.entry(0xda, 4),     // Set underline mode
            Map.entry(0xdb, 4),     // Set sheet feeder bin number
            Map.entry(0xde, 4),     // End of temporary margin
            Map.entry(0xe0, 4),     // Temporary margin
            Map.entry(0xe3, 150),   // Footnote information/options
            Map.entry(0xe4, 6)      // New set footnote
    );

    private final DataBuffer data;

    public WordPerfectConverter(FileEntry fileEntry) {
        this.data = fileEntry.getDataFork();
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler handler) {
        handler.name("WordPerfect");
        data.position(0);
        while (data.hasRemaining()) {
            // Process text until we hit multibyte commands
            processTextUntil(handler, data, ch -> ch >= 0xc0);
            if (!data.hasRemaining()) {
                break;
            }
            int ch = data.readUnsignedByte();
            switch (ch) {
                case 0xc3 -> {
                    // Center the following text
                    handler.text("\n");
                    handler.control(Control.ALIGN_CENTER);
                    data.readBuffer(4); // we ignore the settings
                    processTextUntil(handler, data, c -> c == 0x83);
                    handler.text("\n");
                    handler.control(Control.ALIGN_LEFT);
                }
                case 0xc4 -> {
                    // Align or flush right
                    // A bit made up; the 0x0a is hard-right but the others are based on tab stops
                    handler.text("\n");
                    handler.control(data.readUnsignedByte() == 0x0a ? Control.ALIGN_RIGHT : Control.ALIGN_CENTER);
                    data.readBuffer(3);
                    processTextUntil(handler, data, c -> c == 0x84);
                    handler.text("\n");
                    handler.control(Control.ALIGN_LEFT);
                }
                case 0xc7 -> {
                    // Set page number
                    data.readUnsignedShortBE();
                    int newNumber = data.readUnsignedShortBE();
                    handler.control(Control.SET_PAGE_NUMBER, newNumber);
                    data.readUnsignedByte();
                }
                case 0xcb -> {
                    // Set pitch and/or font.
                    data.readUnsignedShort();   // skip old pitch and font
                    int newPitch = data.readSignedByte();
                    if (newPitch < 0) {
                        newPitch = - newPitch;
                        handler.font(FontFamily.DEFAULT_PROPORTIONAL);
                    }
                    else {
                        handler.font(FontFamily.DEFAULT_MONOSPACE);
                    }
                    handler.control(Control.FONT_SIZE, 72/newPitch);
                    data.readUnsignedShort();   // skip new font and 0xcb
                }
                case 0xd1 -> {
                    // Header/footer
                    data.readUnsignedShort();   // skip old def byte and half-lines
                    data.readUnsignedShort();   // skip $FF $FF
                    data.readUnsignedShort();   // skip left and right margin
                    DataBuffer buffer = captureUntil(data, 0xff);
                    data.readUnsignedByte();    // ignore number of half-lines
                    int def = data.readUnsignedByte();
                    if ((def & 0x02) == 0) {    // 0 = Header A, 1 = Header B
                        handler.section(DocumentSection.HEADER);
                    }
                    else {                      // 2 = Footer A, 3 = Footer B
                        handler.section(DocumentSection.FOOTER);
                    }
                    processTextUntil(handler, buffer, c -> c == 0xff);
                    handler.section(DocumentSection.BODY);
                }
                // Note: a "readBuffer" of a length just ignores the command and it's data (length - 1)
                default -> {
                    if (IGNORED_COMMANDS.containsKey(ch)) {
                        data.readBuffer(IGNORED_COMMANDS.get(ch) - 1);
                    }
                    // Just in case. Scan for the next ch character since it brackets the command.
                    // This is current used to skip variable-length commands that aren't implemented/supported.
                    else {
                        while (data.hasRemaining() && data.peekUnsignedByte() != ch) {
                            data.readUnsignedByte();
                        }
                        data.readUnsignedByte();    // read that last byte
                    }
                }
            }
        }
    }

    /// Common routine to process through text until we either hit the end of data or the
    /// `endFlag` becomes true. This is common logic used in a number of places.
    public void processTextUntil(EventHandler handler, DataBuffer data, Predicate<Integer> endFlag) {
        final StringBuilder sb = new StringBuilder();
        while (data.hasRemaining() && !endFlag.test(data.peekUnsignedByte())) {
            int ch = data.readUnsignedByte();
            if (ch < 0x20) {
                switch (ch) {
                    case 0x09 -> sb.append("\t");
                    // Skipping the "soft" new line
                    case 0x0a -> sb.append("\n");
                    // Skipping the "soft" new page
                    case 0x0c -> {
                        flush(handler, sb);
                        handler.control(Control.PAGE_BREAK);
                    }
                }
            } else if (ch < 0x80) {
                sb.append((char) ch);
            } else {
                flush(handler, sb);
                switch (ch) {
                    // Single byte commands
                    case 0x81 -> {
                        handler.text("\n");
                        handler.control(WordProcessorConverter.Control.ALIGN_RIGHT);
                    }
                    case 0x82, 0x83, 0x84 -> {
                        handler.text("\n");
                        handler.control(WordProcessorConverter.Control.ALIGN_LEFT);
                    }
                    case 0x86 -> {
                        handler.text("\n");
                        handler.control(WordProcessorConverter.Control.ALIGN_CENTER);
                    }
                    case 0x8c -> {
                        handler.text("\n");
                        handler.control(WordProcessorConverter.Control.PAGE_BREAK);
                    }
                    case 0x94 -> handler.control(WordProcessorConverter.Control.BEGIN_UNDERLINE);
                    case 0x95 -> handler.control(WordProcessorConverter.Control.END_UNDERLINE);
                    case 0x9c -> handler.control(WordProcessorConverter.Control.END_BOLD);
                    case 0x9d -> handler.control(WordProcessorConverter.Control.BEGIN_BOLD);
                    case 0xa0 -> handler.control(WordProcessorConverter.Control.NONBREAKING_SPACE);
                    case 0xa9, 0xac -> handler.text("-");
                    case 0xaa, 0xad -> handler.text("-\n");
                    case 0xab, 0xae -> {
                        handler.text("-");
                        handler.control(WordProcessorConverter.Control.PAGE_BREAK);
                    }
                    case 0xbc -> handler.control(WordProcessorConverter.Control.BEGIN_SUPERSCRIPT);
                    case 0xbd -> handler.control(WordProcessorConverter.Control.BEGIN_SUBSCRIPT);
                }
            }
        }
        flush(handler, sb);
    }

    /// Shared buffer flush code.
    public void flush(EventHandler handler, StringBuilder sb) {
        if (!sb.isEmpty()) handler.text(sb.toString());
        sb.setLength(0);
    }

    /// Capture a buffer until the end of buffer or a specific end character is found.
    /// This is used where details about the text come _after_ the text.
    public DataBuffer captureUntil(DataBuffer data, int endFlag) {
        int start = data.position();
        while (data.hasRemaining() && data.peekUnsignedByte() != endFlag) {
            data.readUnsignedByte();
        }
        data.readUnsignedByte();
        return data.slice(start, data.position());
    }
}
