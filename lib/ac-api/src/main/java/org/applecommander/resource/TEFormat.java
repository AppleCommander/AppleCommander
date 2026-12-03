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

import java.util.ArrayList;
import java.util.List;

/// This structure stores text-formatting control information. From this structure, you can
/// access the rulers and styles defined for the text.
public record TEFormat(int version, List<TERuler> theRulerList, List<TEStyle> theStyleList, List<StyleItem> theStyles) {
    public TEFormat(DataBuffer data) {
        int version = data.readUnsignedShort();
        int rulerListLength = data.readInt();
        DataBuffer rulerListData = data.readBuffer(rulerListLength);
        List<TERuler> theRulerList = new ArrayList<>();
        while (rulerListData.hasRemaining() && rulerListData.remainingBytes() >= TERuler.MINIMUM_LENGTH) {
            theRulerList.add(new TERuler(rulerListData));
        }
        int styleListLength = data.readInt();
        DataBuffer styleListData = data.readBuffer(styleListLength);
        List<TEStyle> theStyleList = new ArrayList<>();
        while (styleListData.hasRemaining()) {
            theStyleList.add(new TEStyle(styleListData));
        }
        int numberOfStyles = data.readInt();
        List<StyleItem> theStyles = new ArrayList<>();
        while (numberOfStyles-- > 0) {
            theStyles.add(new StyleItem(data));
        }
        this(version, theRulerList, theStyleList, theStyles);
    }
}
