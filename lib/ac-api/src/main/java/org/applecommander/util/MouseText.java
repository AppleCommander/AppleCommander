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
package org.applecommander.util;

/// Common MouseText handling.
public class MouseText {
    /// Translate a string that may have MouseText characters.
    public static String convert(String string) {
        StringBuilder sb = new StringBuilder();
        string.chars().forEach(ch -> sb.append(convert(ch)));
        return sb.toString();
    }

    /// Translate MouseText characters following the information given
    /// [here](https://www.kreativekorp.com/charset/encoding/x-apple2gs/).
    public static String convert(int ch) {
        StringBuilder sb = new StringBuilder();
        switch (ch) {
            case 0xc0 -> {
                sb.append(Character.toChars(0x1FBE9));
                sb.append(Character.toChars(0x1FBEB));
            }
            case 0xc1 -> {
                sb.append(Character.toChars(0x1FBE1));
                sb.append(Character.toChars(0x1FBE3));
            }
            case 0xc2 -> sb.append(Character.toChars(0x1fbb0));
            case 0xc3 -> {
                sb.append(Character.toChars(0x231B));
                sb.append(Character.toChars(0xFE0E));
            }
            case 0xc4 -> sb.append(Character.toChars(0x2713));
            case 0xc5 -> sb.append(Character.toChars(0x1FBB1));
            case 0xc6 -> sb.append(Character.toChars(0x1FBB4));
            case 0xc7 -> sb.append(Character.toChars(0x1FB81));
            case 0xc8 -> sb.append(Character.toChars(0x2190));
            case 0xc9 -> sb.append(Character.toChars(0x2026));
            case 0xca -> sb.append(Character.toChars(0x2193));
            case 0xcb -> sb.append(Character.toChars(0x2191));
            case 0xcc -> sb.append(Character.toChars(0x2594));
            case 0xcd -> sb.append(Character.toChars(0x21B2));
            case 0xce -> sb.append(Character.toChars(0x2589));
            case 0xcf -> sb.append(Character.toChars(0x1FBB5));
            case 0xd0 -> sb.append(Character.toChars(0x1FBB6));
            case 0xd1 -> sb.append(Character.toChars(0x1FBB7));
            case 0xd2 -> sb.append(Character.toChars(0x1FBB8));
            case 0xd3 -> sb.append(Character.toChars(0x2500));
            case 0xd4 -> sb.append(Character.toChars(0x1FB7C));
            case 0xd5 -> sb.append(Character.toChars(0x2192));
            case 0xd6 -> sb.append(Character.toChars(0x1FB95));
            case 0xd7 -> sb.append(Character.toChars(0x1FB96));
            case 0xd8 -> sb.append(Character.toChars(0x1FBB9));
            case 0xd9 -> sb.append(Character.toChars(0x1FBBA));
            case 0xda -> sb.append(Character.toChars(0x2595));
            case 0xdb -> sb.append(Character.toChars(0x25C6));
            case 0xdc -> sb.append(Character.toChars(0x1FB80));
            case 0xdd -> sb.append(Character.toChars(0x1FBBB));
            case 0xde -> sb.append(Character.toChars(0x1FBBC));
            case 0xdf -> sb.append(Character.toChars(0x258F));
            default -> sb.append((char) ch);
        }
        return sb.toString();
    }
}
