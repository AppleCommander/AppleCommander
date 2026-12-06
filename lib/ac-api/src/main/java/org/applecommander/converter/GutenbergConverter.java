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

public class GutenbergConverter implements WordProcessorConverter {
    private final DataBuffer data;

    public GutenbergConverter(FileEntry fileEntry) {
        this.data = fileEntry.getDataFork();
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler handler) {
        data.position(0);
        StringBuilder control = new StringBuilder();
        StringBuilder text = new StringBuilder();
        boolean inHeader = false;
        boolean isLeftAligned = true;   // Uncertain, but these seem to turn off at the line ending
        while (data.hasRemaining()) {
            int ch = data.readUnsignedByte();
            if (ch == 0) {
                break;
            }
            if (ch < 0x83) {
                switch (ch) {
                    case 0x0a, 0x0b -> text.append("´");
                    case 0x0c, 0x0d -> text.append('`');
                    case 0x0e, 0x0f -> text.append('^');
                    case 0x10, 0x11 -> text.append("¨");
                    case 0x12, 0x13 -> text.append('~');
                    case 0x1b -> text.append(Character.toString(0x1f780));
                    case 0x1c -> text.append("©");
                    case 0x1d -> text.append(Character.toString(0x1f782));
                    case 0x20 -> text.append("❚");
                    case 0x3c -> text.append("«");
                    case 0x3e -> text.append("»");
                    case 0x7f -> text.append("·");
                    case 0x82 -> text.append("❙");
                    default -> text.append("?");
                }
            }
            else {
                ch &= 0x7f;
                if (!control.isEmpty()) {
                    control.append((char)ch);
                    if (ch == '>') {
                        switch (control.toString()) {
                            case "<P1>", "<P2>", "<P3>" -> text.append("\n");
                            case "<H1>", "<H2>", "<H3>", "<H4>", "<G1>", "<G2>", "<G3>", "<G4>" -> {
                                handler.section(DocumentSection.HEADER);
                                inHeader = true;
                            }
                            case "<QC>" -> {
                                handler.control(Control.ALIGN_CENTER);
                                isLeftAligned = false;
                            }
                            case "<QL>" -> {
                                handler.control(Control.ALIGN_LEFT);
                                isLeftAligned = true;
                            }
                            case "<QR>" -> {
                                handler.control(Control.ALIGN_RIGHT);
                                isLeftAligned = false;
                            }
                            case "<JU>" -> {
                                handler.control(Control.ALIGN_JUSTIFY);
                                isLeftAligned = false;
                            }
                            case "<P8>" -> handler.control(Control.PAGE_BREAK);
                            case "<S4>", "<S5>" -> handler.control(Control.SPACING_DOUBLE);
                            case "<NB>" -> handler.control(Control.NONBREAKING_SPACE);
                            case "<B1>", "<BO>" -> handler.control(Control.BEGIN_BOLD);
                            case "<B2>", "<KB>" -> handler.control(Control.END_BOLD);
                            case "<I1>" -> handler.control(Control.BEGIN_ITALIC);
                            case "<I2>" -> handler.control(Control.END_ITALIC);
                            case "<UL>" -> handler.control(Control.BEGIN_UNDERLINE);
                            case "<KU>" -> handler.control(Control.END_UNDERLINE);
                            case "<PO>","<QO>" -> handler.font(FontFamily.DEFAULT_PROPORTIONAL);
                            case "<CO>", "<DO>", "<EO>", "<MO>", "<UO>", "<PE>", "<CE>" -> handler.font(FontFamily.DEFAULT_MONOSPACE);
                        }
                        control.setLength(0);
                    }
                }
                else if (ch == '<') {
                    if (!text.isEmpty()) {
                        handler.text(text.toString());
                        text.setLength(0);
                    }
                    control.append((char)ch);
                }
                else {
                    text.append((char)ch);
                    if (ch == 0x0d && inHeader) {
                        if (!text.isEmpty()) {
                            handler.text(text.toString());
                            text.setLength(0);
                        }
                        if (!isLeftAligned) {
                            handler.control(Control.ALIGN_LEFT);
                            isLeftAligned = true;
                        }
                        handler.section(DocumentSection.BODY);
                        inHeader = false;
                    }
                }
            }
        }
        if (!text.isEmpty()) {
            handler.text(text.toString());
            text.setLength(0);
        }
    }
}
