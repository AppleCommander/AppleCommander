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

/// The `TEFormat` structure contains an array of `StyleItem` substructures, which define the
/// text characters that use a particular style. Each element of this array refers to the style
/// information for a series of characters. Taken consecutively, the array of `StyleItem`
/// structures completely defines the styles for the entire record.
public record StyleItem(int length, int offset) {
    public StyleItem(DataBuffer data) {
        int length = data.readInt();
        int offset = data.readInt();
        this(length, offset);
    }

    public boolean isUnused() {
        return length == 0xffffffff;
    }
}
