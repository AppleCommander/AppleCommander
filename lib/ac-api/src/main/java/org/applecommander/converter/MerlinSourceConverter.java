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

public class MerlinSourceConverter implements TextConverter {
    public final int[] TAB_STOPS = { 10, 16, 27 };
    public final int TAB_COMMENT = TAB_STOPS.length-1;

    /// Convert the file entry's data to text.
    @Override
    public String read(FileEntry fileEntry) {
        return toText(fileEntry.getDataFork());
    }

    /// Convert the data to text.
    @Override
    public String toText(DataBuffer data) {
        StringBuilder sb = new StringBuilder();
        data.position(0);
        while (data.hasRemaining()) {
            sb.append(readLine(data));
        }
        return sb.toString();
    }

    public String readLine(DataBuffer data) {
        StringBuilder sb = new StringBuilder();
        boolean inComment = false;
        boolean inQuote = false;
        int tabNumber = 0;
        while (data.hasRemaining()) {
            int ch = data.readUnsignedByte() & 0x7f;
            if (ch == 0x0d) {
                sb.append("\n");
                break;
            }
            else if (inComment) {
                sb.append((char)ch);
            }
            else if (ch == '*' && sb.isEmpty()) {
                inComment = true;
                sb.append((char)ch);
            }
            else if (ch == ';') {
                inComment = true;
                while (sb.length() < TAB_STOPS[TAB_COMMENT]) {
                    sb.append(' ');
                }
                sb.append((char)ch);
            }
            else if (ch == '"' || ch == '\'') {
                inQuote = !inQuote;
                sb.append((char)ch);
            }
            else if (inQuote) {
                sb.append((char)ch);
            }
            else if (ch == ' ') {
                if (tabNumber < TAB_STOPS.length) {
                    while (sb.length() < TAB_STOPS[tabNumber]) {
                        sb.append(' ');
                    }
                }
                tabNumber++;
            }
            else {
                sb.append((char)ch);
            }
        }
        return sb.toString();
    }
}
