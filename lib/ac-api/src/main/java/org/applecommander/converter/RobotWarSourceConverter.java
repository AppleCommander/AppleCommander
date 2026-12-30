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

import java.io.StringWriter;

/// Translate the RobotWar source code to text. It's high ASCII but no
/// CR. Just the `]` as the beginning of line/next line marker.
public class RobotWarSourceConverter implements TextConverter {
    /// Convert the file entry's data to text.
    @Override
    public String read(FileEntry fileEntry) {
        DataBuffer data = fileEntry.getDataFork();
        return toText(data);
    }

    /// Convert the data to text.
    @Override
    public String toText(DataBuffer data) {
        StringWriter sw = new StringWriter();
        data.position(0);
        while (data.hasRemaining()) {
            int ch = data.readUnsignedByte() & 0x7f;
            if (ch != 0) {
                if (ch == ']') {
                    sw.append("\n]");
                } else {
                    sw.append((char)ch);
                }
            }
        }
        return sw.toString();
    }
}
