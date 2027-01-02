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

import com.google.common.base.Strings;
import org.applecommander.filestore.FileEntry;
import org.applecommander.util.AppleCharacterSet;
import org.applecommander.util.DataBuffer;

import static org.applecommander.converter.AppleWorksCommon.makeVersionText;

/// Converts an AppleWorks Word Processor (AWP) document to a word processor event stream.
public class AppleWorksWordProcessorConverter implements WordProcessorConverter {
    private final DataBuffer data;

    public AppleWorksWordProcessorConverter(FileEntry fileEntry) {
        this(fileEntry.getDataFork());
    }
    public AppleWorksWordProcessorConverter(DataBuffer data) {
        this.data = data;
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler handler) {
        final int sfMinVers = data.getUnsignedByte(183);
        handler.name(makeVersionText("AppleWorks WP", sfMinVers));
        data.position(300);
        boolean first = true;
        DocumentSection currentSection = DocumentSection.BODY;
        while (data.hasRemaining()) {
            int byte0 = data.readUnsignedByte();
            int byte1 = data.readUnsignedByte();
            if (first && sfMinVers > 0) {
                first = false;
                continue;
            }
            first = false;
            if (byte0 == 0xff && byte1 == 0xff) {
                break;
            }
            switch (byte1) {
                case 0x00 -> {
                    DataBuffer record = data.readBuffer(byte0);
                    // These are adjusted since we already read bytes 0 and 1.
                    if (record.getUnsignedByte(0) != 0xff) {
                        int len = record.getUnsignedByte(1);
                        boolean addCR = len >= 0x80;
                        len &= 0x7f;
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < len; i++) {
                            int ch = record.getUnsignedByte(i + 2);
                            if (ch >= 0x20) {
                                sb.append(AppleCharacterSet.forMouseTextChar(ch));
                            } else if (ch == 0x16) {
                                // Tab; the tab fill bytes ($17) that may follow it are not output.
                                sb.append('\t');
                            } else {
                                if (!sb.isEmpty()) {
                                    handler.text(sb.toString());
                                    sb.setLength(0);
                                }
                                switch (ch) {
                                    case 0x01 -> handler.control(Control.BEGIN_BOLD);
                                    case 0x02 -> handler.control(Control.END_BOLD);
                                    case 0x03 -> handler.control(Control.BEGIN_SUPERSCRIPT);
                                    case 0x04 -> handler.control(Control.END_SUPERSCRIPT);
                                    case 0x05 -> handler.control(Control.BEGIN_SUBSCRIPT);
                                    case 0x06 -> handler.control(Control.END_SUBSCRIPT);
                                    case 0x07 -> handler.control(Control.BEGIN_UNDERLINE);
                                    case 0x08 -> handler.control(Control.END_UNDERLINE);
                                    case 0x09 -> handler.control(Control.SHOW_PAGE_NUMBER);
                                    case 0x0b -> handler.control(Control.NONBREAKING_SPACE);
                                    case 0x0e -> handler.control(Control.PRINT_DATE);
                                    case 0x0f -> handler.control(Control.PRINT_TIME);
                                }
                            }
                        }
                        if (addCR) sb.append("\n");
                        if (!sb.isEmpty()) {
                            handler.text(sb.toString());
                            sb.setLength(0);
                        }
                    }
                }
                case 0xd0 -> handler.text("\n");
                case 0xd5,0xd6 -> handler.section(DocumentSection.BODY);
                case 0xd7 -> handler.control(Control.ALIGN_RIGHT);
                case 0xde -> handler.text(Strings.repeat(" ", byte0));
                case 0xdf -> handler.control(Control.ALIGN_JUSTIFY);
                case 0xe0 -> handler.control(Control.ALIGN_LEFT);
                case 0xe1 -> handler.control(Control.ALIGN_CENTER);
                case 0xe6 -> handler.control(Control.SPACING_SINGLE);
                case 0xe7 -> handler.control(Control.SPACING_DOUBLE);
                case 0xe8 -> handler.control(Control.SPACING_TRIPLE);
                case 0xe9 -> handler.control(Control.PAGE_BREAK);
                case 0xec -> {
                    currentSection = DocumentSection.HEADER;
                    handler.section(DocumentSection.HEADER);
                }
                case 0xed -> {
                    currentSection = DocumentSection.FOOTER;
                    handler.section(DocumentSection.FOOTER);
                }
                case 0xef -> handler.control(Control.SET_PAGE_NUMBER, byte0);
                case 0xfe -> handler.control(Control.SET_PAGE_NUMBER, byte0 + 256);
                default -> {}
            }
            // Check if we need to turn off headers or footers.
            if (currentSection != DocumentSection.BODY && byte1 != 0xec && byte1 != 0xed) {
                handler.section(DocumentSection.BODY);
                currentSection = DocumentSection.BODY;
            }
        }
    }
}
