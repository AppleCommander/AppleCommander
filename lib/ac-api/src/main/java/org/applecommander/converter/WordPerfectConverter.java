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

    /// Convert the given data fork (used by the text filter, which reads the file itself).
    public WordPerfectConverter(DataBuffer data) {
        this.data = data;
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler events) {
        LineTracker handler = new LineTracker(events);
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
                    // Center the following text, up to $83, as a line of its own
                    handler.startLine();
                    handler.control(Control.ALIGN_CENTER);
                    data.readBuffer(4); // we ignore the settings
                    processTextUntil(handler, data, c -> c == 0x83);
                    endAlignedLine(handler, 0x83);
                }
                case 0xc4 -> {
                    // Align or flush right, up to $84, as a line of its own
                    // A bit made up; the 0x0a is hard-right but the others are based on tab stops
                    handler.startLine();
                    handler.control(data.readUnsignedByte() == 0x0a ? Control.ALIGN_RIGHT : Control.ALIGN_CENTER);
                    data.readBuffer(3);
                    processTextUntil(handler, data, c -> c == 0x84);
                    endAlignedLine(handler, 0x84);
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
                    if (newPitch != 0) handler.control(Control.FONT_SIZE, 72/newPitch);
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
                    skipClosingCode(0xd1);
                    if ((def & 0x02) == 0) {    // 0 = Header A, 1 = Header B
                        handler.section(DocumentSection.HEADER);
                    }
                    else {                      // 2 = Footer A, 3 = Footer B
                        handler.section(DocumentSection.FOOTER);
                    }
                    processTextUntil(handler, buffer, c -> c == 0xff);
                    handler.section(DocumentSection.BODY);
                    handler.restoreLine();
                }
                case 0xcc -> {
                    // Set temporary margin (the Indent key): the text after it starts at a new
                    // margin, which plain text shows as a tab
                    data.readBuffer(3);
                    handler.text("\t");
                }
                case 0xd2 -> {
                    // Footnote: $01, number, $FF, two margin bytes, the note text, $D2.
                    // There is no footnote section, so the note is given in brackets where it is.
                    if (data.remainingBytes() > 5 && data.getUnsignedByte(data.position() + 2) == 0xff) {
                        data.readBuffer(5);
                        handler.text("[");
                        processTextUntil(handler, data, c -> c == 0xd2);
                        handler.text("]");
                        if (data.hasRemaining()) data.readUnsignedByte();
                    }
                    else {
                        while (data.hasRemaining() && data.readUnsignedByte() != 0xd2) { }
                    }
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
                    case 0x0a -> sb.append("\n");
                    // The "soft" new line and new page stand for the space where a line wrapped
                    case 0x0b, 0x0d -> sb.append(" ");
                    case 0x0c -> {
                        sb.append("\n");
                        flush(handler, sb);
                        handler.control(Control.PAGE_BREAK);
                    }
                }
            } else if (ch < 0x80) {
                sb.append((char) ch);
            } else {
                flush(handler, sb);
                switch (ch) {
                    // Single byte commands; they change the alignment but do not end the line
                    case 0x81 -> handler.control(WordProcessorConverter.Control.ALIGN_RIGHT);
                    case 0x82, 0x83, 0x84 -> handler.control(WordProcessorConverter.Control.ALIGN_LEFT);
                    case 0x86 -> handler.control(WordProcessorConverter.Control.ALIGN_CENTER);
                    case 0x8c -> {
                        handler.text("\n");
                        handler.control(WordProcessorConverter.Control.PAGE_BREAK);
                    }
                    case 0x94 -> handler.control(WordProcessorConverter.Control.BEGIN_UNDERLINE);
                    case 0x95 -> handler.control(WordProcessorConverter.Control.END_UNDERLINE);
                    case 0x9c -> handler.control(WordProcessorConverter.Control.END_BOLD);
                    case 0x9d -> handler.control(WordProcessorConverter.Control.BEGIN_BOLD);
                    case 0xa0 -> handler.control(WordProcessorConverter.Control.NONBREAKING_SPACE);
                    // Hard hyphen, also at the end of a line or page, where the break is soft
                    case 0xa9, 0xaa, 0xab -> handler.text("-");
                    // Soft hyphens (0xac, and 0xad or 0xae where a line or page wrapped) are not
                    // printed once the text is wrapped again, so they give no text
                    case 0xac, 0xad, 0xae -> { }
                    case 0xbc -> handler.control(WordProcessorConverter.Control.BEGIN_SUPERSCRIPT);
                    case 0xbd -> handler.control(WordProcessorConverter.Control.BEGIN_SUBSCRIPT);
                }
            }
        }
        flush(handler, sb);
    }

    /// End a centered or aligned line: read its end code and the hard return after it, if
    /// any, then end the line once and go back to left alignment.
    private void endAlignedLine(EventHandler handler, int endCode) {
        if (data.hasRemaining() && data.peekUnsignedByte() == endCode) data.readUnsignedByte();
        if (data.hasRemaining() && data.peekUnsignedByte() == 0x0a) data.readUnsignedByte();
        handler.text("\n");
        handler.control(Control.ALIGN_LEFT);
    }

    /// A multibyte command ends by repeating its code. Skip that closing code when it is
    /// there, but not when it is the start of the next command of the same kind, whose
    /// fourth and fifth bytes are $FF $FF.
    private void skipClosingCode(int code) {
        int at = data.position();
        if (at >= data.limit() || data.getUnsignedByte(at) != code) return;
        boolean nextCommand = at + 4 < data.limit()
                && data.getUnsignedByte(at + 3) == 0xff && data.getUnsignedByte(at + 4) == 0xff;
        if (!nextCommand) data.readUnsignedByte();
    }

    /// Passes events on, and remembers whether the body text so far ends with a new line,
    /// so a centered line starts a new line only when it is needed.
    private static final class LineTracker implements EventHandler {
        private final EventHandler handler;
        private boolean atLineStart = true;
        private boolean bodyAtLineStart = true;

        LineTracker(EventHandler handler) {
            this.handler = handler;
        }
        /// End the current line unless it is empty.
        void startLine() {
            if (!atLineStart) text("\n");
        }
        /// Back in the body after a header or footer: the body's line state applies again.
        void restoreLine() {
            atLineStart = bodyAtLineStart;
        }
        @Override
        public void name(String name) {
            handler.name(name);
        }
        @Override
        public void text(String text) {
            if (!text.isEmpty()) atLineStart = text.endsWith("\n");
            handler.text(text);
        }
        @Override
        public void control(Control control, int... args) {
            handler.control(control, args);
        }
        @Override
        public void section(DocumentSection documentSection) {
            if (documentSection != DocumentSection.BODY) bodyAtLineStart = atLineStart;
            handler.section(documentSection);
        }
        @Override
        public void font(FontFamily fontFamily) {
            handler.font(fontFamily);
        }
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
        return data.slice(start, data.position() - start);
    }
}
