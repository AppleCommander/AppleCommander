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

/// Defines the characteristics of a `TextEdit` ruler.
public record TERuler(int leftMargin, int leftIndent, int rightMargin, int just, int extraLS, int userData,
                      List<TabItem> theTabs, int regularTab) {
    public static final int MINIMUM_LENGTH = 20;

    public TERuler(DataBuffer data) {
        int leftMargin = data.readUnsignedShort();
        int leftIndent = data.readUnsignedShort();
        int rightMargin = data.readUnsignedShort();
        int just = data.readUnsignedShort();
        int extraLS = data.readUnsignedShort();
        int flags = data.readUnsignedShort();
        int userData = data.readInt();
        int tabType = data.readUnsignedShort();
        int regularTab = 0;
        List<TabItem> theTabs = new ArrayList<>();
        switch (tabType) {
            case 1 -> regularTab = data.readUnsignedShort();
            case 2 -> {
                while (true) {
                    int tabKind = data.readUnsignedShort();
                    if (tabKind == 0xffff) {
                        break;
                    }
                    int tabData = data.readUnsignedShort();
                    theTabs.add(new TabItem(tabKind, tabData));
                }
            }
        }
        this(leftMargin, leftIndent, rightMargin, just, extraLS, flags, theTabs, regularTab);
    }

    public boolean noTabsSet() {
        return theTabs.isEmpty() && regularTab == 0;
    }

    public Justification getJustification() {
        return switch (just) {
            case -1 -> Justification.RIGHT;
            case 1 -> Justification.CENTER;
            case 2 -> Justification.FULL;
            default -> Justification.LEFT;
        };
    }

    public enum Justification {
        LEFT, RIGHT, CENTER, FULL
    }
}
