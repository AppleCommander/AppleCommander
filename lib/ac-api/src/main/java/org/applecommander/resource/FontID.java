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

/// A `FontID` record specifies a font by family, style, and size.
public record FontID(int id) {
    public FontID(DataBuffer data) {
        this(data.readInt());
    }
    public int getFamilyNumber() {
        return id & 0xffff;
    }
    public FontFamily getFamily() {
        final int familyNumber = getFamilyNumber();
        for (FontFamily family : FontFamily.values()) {
            if (family.id == familyNumber) {
                return family;
            }
        }
        return FontFamily.SHASTON;
    }
    public int getStyle() {
        return (id >> 16) & 0xff;
    }
    public boolean isShadow() {
        return (getStyle() & 0x10) != 0;
    }
    public boolean isOutline() {
        return (getStyle() & 0x08) != 0;
    }
    public boolean isUnderline() {
        return (getStyle() & 0x04) != 0;
    }
    public boolean isItalic() {
        return (getStyle() & 0x02) != 0;
    }
    public boolean isBold() {
        return (getStyle() & 0x01) != 0;
    }
    public int getSize() {
        return (id >> 24) & 0xff;
    }
}
