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

/// Convert a MagicWindow "unformatted" document (type `B`).
/// This attempts to capture the header/footer _and_ to apply pagination.
///
/// Generally, the first 256 bytes:
///
/// | Offset | Length | Notes |
/// | :--- | :--- | :--- |
/// | +0 | 1 | `$8D` |
/// | +1 | 1 | Line number of header or footer. Generically, &lt; 30 will be header, &gt; 30 will be footer. |
/// | +2 | 80 | Text of line. High bit marks valid; most of the time unused spaces are `$20`. |
/// | +82 | 80 | Possibly second line? Not always, sometimes this filled with `$80` or `$00`. |
/// | +162 | 1 | Page length. Default is 66. |
/// | +163 | 1 | Top margin. Default is 6. |
/// | +164 | 1 | Length of page. Default is 54. |
/// | +165 | 1 | Page width. Default is 85. |
/// | +166 | 1 | Left margin. Default is 8. |
/// | +167 | 1 | Text width. Default is 64. |
/// | ... | ... |
/// | +255 | `$8D` |
public class MagicWindowFormattedDocument implements WordProcessorConverter {
    private final DataBuffer data;

    public MagicWindowFormattedDocument(FileEntry fileEntry) {
        this(fileEntry.getDataFork());
    }
    public MagicWindowFormattedDocument(DataBuffer data) {
        this.data = data;
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler handler) {
        handler.name("MagicWindow");
        data.position(0);
        DataBuffer header = data.readBuffer(256);
        // Allows us to force pagination.
        final int topMargin = header.getUnsignedByte(163);
        final int pageLength = header.getUnsignedByte(164);
        // Header/Footer ("title")
        final String title = header.getFixedLengthString(2, 80).trim();
        if (!title.isEmpty()) {
            if (header.getUnsignedByte(1) <= topMargin) {
                handler.section(DocumentSection.HEADER);
            } else {
                handler.section(DocumentSection.FOOTER);
            }
            for (String part : title.splitWithDelimiters("#+", 5)) {
                if (part.contains("#")) {
                    handler.control(Control.SHOW_PAGE_NUMBER);
                }
                else {
                    handler.text(part);
                }
            }
            handler.section(DocumentSection.BODY);
        }
        // Document body
        StringBuilder sb = new StringBuilder();
        int line = 0;
        boolean isBold = false;
        boolean isSuperscript = false;
        boolean isSubscript = false;
        boolean isAlternateFont = false;
        handler.font(FontFamily.DEFAULT_MONOSPACE);
        while (data.hasRemaining()) {
            int ch = data.readUnsignedByte();
            switch (ch) {
                // Pica font (ignored)
                case 0x8e -> {}
                // Elite font (ignored)
                case 0x93 -> {}
                // Condensed font (ignored)
                case 0x94 -> {}
                // Bold font (0x9d), Double-strike (0x9a)
                case 0x9d, 0x9a -> {
                    flush(handler, sb);
                    isBold = !isBold;
                    handler.control(isBold ? Control.BEGIN_BOLD : Control.END_BOLD);
                }
                // Superscript
                case 0x81 -> {
                    flush(handler, sb);
                    isSuperscript = !isSuperscript;
                    handler.control(isSuperscript ? Control.BEGIN_SUPERSCRIPT : Control.END_SUPERSCRIPT);
                }
                // Subscript
                case 0x82 -> {
                    flush(handler, sb);
                    isSubscript = !isSubscript;
                    handler.control(isSubscript ? Control.BEGIN_SUBSCRIPT : Control.END_SUBSCRIPT);
                }
                // Double size font (ignored)
                case 0x98 -> {}
                // Alternate font
                case 0x86 -> {
                    flush(handler, sb);
                    isAlternateFont = !isAlternateFont;
                    handler.font(isAlternateFont ? FontFamily.MONACO : FontFamily.DEFAULT_MONOSPACE);
                }
                default -> {
                    sb.append((char)(ch & 0x7f));
                    if (ch == 0x8d) {
                        flush(handler, sb);
                        line++;
                        if (line >= pageLength) {
                            handler.control(Control.PAGE_BREAK);
                            line = 0;
                        }
                    }
                }
            }
        }
        if (!sb.isEmpty()) {
            handler.text(sb.toString());
        }
    }

    private void flush(EventHandler handler, StringBuilder sb) {
        if (!sb.isEmpty()) {
            handler.text(sb.toString());
            sb.setLength(0);
        }
    }
}
