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
package org.applecommander.resource;

import org.applecommander.util.DataBuffer;

/// This structure defines the font and color characteristics of a style of text in the `TextEdit`
/// record.
public record TEStyle(FontID fontID, int foreColor, int backColor, int userData) {
    public static final int SIZE = 12;
    public TEStyle(DataBuffer data) {
        FontID fontID = new FontID(data);
        int foreColor = data.readUnsignedShort();
        int backColor = data.readUnsignedShort();
        int userData = data.readInt();
        this(fontID, foreColor, backColor, userData);
    }
}
