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

import org.apache.commons.lang3.SystemUtils;

/// Common Apple character set handling.
///
/// Note: If we use a String, Java marks any unknown characters with
/// the question-mark glyph and there is nothing left to convert!
public class AppleCharacterSet {
    /// Translate a string that may have MouseText characters.
    public static String forMouseText(String string) {
        StringBuilder sb = new StringBuilder();
        string.chars().forEach(ch -> sb.append(forMouseTextChar(ch)));
        return sb.toString();
    }

    /// Translate MouseText characters into Unicode following the information
    /// given [here](https://www.kreativekorp.com/charset/encoding/x-apple2gs/).
    /// Note that this assumes that MouseText is embedded in the `0xCn` and
    /// `0xDn` range.
    public static String forMouseTextChar(int ch) {
        StringBuilder sb = new StringBuilder();
        switch (ch) {
            case 0xc0 -> addClosedApple(sb);
            case 0xc1 -> addOpenApple(sb);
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

    /// Translate a sequence of bytes that may have IIGS Characters.
    public static String forIIGSText(DataBuffer slice) {
        StringBuilder sb = new StringBuilder();
        while (slice.hasRemaining()) {
            sb.append(forIIGSChar(slice.readUnsignedByte()));
        }
        return sb.toString();
    }

    /// Translate a IIGS character into Unicode.  Note that this also
    /// handles the Apple II tab and carriage-return translation to ensure
    /// uniform output.
    public static String forIIGSChar(int ch) {
        StringBuilder sb = new StringBuilder();
        switch (ch) {
            case 0x09 -> sb.append("\t");
            case 0x0d -> sb.append("\n");
            case 0x11 -> addClosedApple(sb);
            case 0x12 -> sb.append(Character.toChars(0x2713));
            case 0x13 -> sb.append(Character.toChars(0x25c6));
            case 0x14 -> addOpenApple(sb);
            // $80-$9F: accented letters, as in Mac OS Roman.
            case 0x80 -> sb.append(Character.toChars(0xc4));
            case 0x81 -> sb.append(Character.toChars(0xc5));
            case 0x82 -> sb.append(Character.toChars(0xc7));
            case 0x83 -> sb.append(Character.toChars(0xc9));
            case 0x84 -> sb.append(Character.toChars(0xd1));
            case 0x85 -> sb.append(Character.toChars(0xd6));
            case 0x86 -> sb.append(Character.toChars(0xdc));
            case 0x87 -> sb.append(Character.toChars(0xe1));
            case 0x88 -> sb.append(Character.toChars(0xe0));
            case 0x89 -> sb.append(Character.toChars(0xe2));
            case 0x8a -> sb.append(Character.toChars(0xe4));
            case 0x8b -> sb.append(Character.toChars(0xe3));
            case 0x8c -> sb.append(Character.toChars(0xe5));
            case 0x8d -> sb.append(Character.toChars(0xe7));
            case 0x8e -> sb.append(Character.toChars(0xe9));
            case 0x8f -> sb.append(Character.toChars(0xe8));
            case 0x90 -> sb.append(Character.toChars(0xea));
            case 0x91 -> sb.append(Character.toChars(0xeb));
            case 0x92 -> sb.append(Character.toChars(0xed));
            case 0x93 -> sb.append(Character.toChars(0xec));
            case 0x94 -> sb.append(Character.toChars(0xee));
            case 0x95 -> sb.append(Character.toChars(0xef));
            case 0x96 -> sb.append(Character.toChars(0xf1));
            case 0x97 -> sb.append(Character.toChars(0xf3));
            case 0x98 -> sb.append(Character.toChars(0xf2));
            case 0x99 -> sb.append(Character.toChars(0xf4));
            case 0x9a -> sb.append(Character.toChars(0xf6));
            case 0x9b -> sb.append(Character.toChars(0xf5));
            case 0x9c -> sb.append(Character.toChars(0xfa));
            case 0x9d -> sb.append(Character.toChars(0xf9));
            case 0x9e -> sb.append(Character.toChars(0xfb));
            case 0x9f -> sb.append(Character.toChars(0xfc));
            case 0xa0 -> sb.append(Character.toChars(0x2020));
            case 0xa1 -> sb.append(Character.toChars(0xb0));
            case 0xa2 -> sb.append(Character.toChars(0xa2));
            case 0xa3 -> sb.append(Character.toChars(0xa3));
            case 0xa4 -> sb.append(Character.toChars(0xa7));
            case 0xa5 -> sb.append(Character.toChars(0x2022));
            case 0xa6 -> sb.append(Character.toChars(0xb6));
            case 0xa7 -> sb.append(Character.toChars(0xdf));
            case 0xa8 -> sb.append(Character.toChars(0xae));
            case 0xa9 -> sb.append(Character.toChars(0xa9));
            case 0xaa -> sb.append(Character.toChars(0x2122));
            case 0xab -> sb.append(Character.toChars(0xb4));
            case 0xac -> sb.append(Character.toChars(0xa8));
            case 0xad -> sb.append(Character.toChars(0x2260));
            case 0xae -> sb.append(Character.toChars(0xc6));
            case 0xaf -> sb.append(Character.toChars(0xd8));
            case 0xb0 -> sb.append(Character.toChars(0x221e));
            case 0xb1 -> sb.append(Character.toChars(0xb1));
            case 0xb2 -> sb.append(Character.toChars(0x2264));
            case 0xb3 -> sb.append(Character.toChars(0x2265));
            case 0xb4 -> sb.append(Character.toChars(0xa5));
            case 0xb5 -> sb.append(Character.toChars(0xb5));
            case 0xb6 -> sb.append(Character.toChars(0x2202));
            case 0xb7 -> sb.append(Character.toChars(0x2211));
            case 0xb8 -> sb.append(Character.toChars(0x220f));
            case 0xb9 -> sb.append(Character.toChars(0x03c0));
            case 0xba -> sb.append(Character.toChars(0x222b));
            case 0xbb -> sb.append(Character.toChars(0xaa));
            case 0xbc -> sb.append(Character.toChars(0xba));
            case 0xbd -> sb.append(Character.toChars(0x03a9));
            case 0xbe -> sb.append(Character.toChars(0xe6));
            case 0xbf -> sb.append(Character.toChars(0xf8));
            case 0xc0 -> sb.append(Character.toChars(0xbf));
            case 0xc1 -> sb.append(Character.toChars(0xa1));
            case 0xc2 -> sb.append(Character.toChars(0xac));
            case 0xc3 -> sb.append(Character.toChars(0x221a));
            case 0xc4 -> sb.append(Character.toChars(0x0192));
            case 0xc5 -> sb.append(Character.toChars(0x2248));
            case 0xc6 -> sb.append(Character.toChars(0x2206));
            case 0xc7 -> sb.append(Character.toChars(0xab));
            case 0xc8 -> sb.append(Character.toChars(0xbb));
            case 0xc9 -> sb.append(Character.toChars(0x2026));
            case 0xca -> sb.append(' ');    // the no-break space, shown as a space
            case 0xcb -> sb.append(Character.toChars(0xc0));
            case 0xcc -> sb.append(Character.toChars(0xc3));
            case 0xcd -> sb.append(Character.toChars(0xd5));
            case 0xce -> sb.append(Character.toChars(0x0152));
            case 0xcf -> sb.append(Character.toChars(0x0153));
            case 0xd0 -> sb.append(Character.toChars(0x2013));
            case 0xd1 -> sb.append(Character.toChars(0x2014));
            case 0xd2 -> sb.append(Character.toChars(0x201c));
            case 0xd3 -> sb.append(Character.toChars(0x201d));
            case 0xd4 -> sb.append(Character.toChars(0x2018));
            case 0xd5 -> sb.append(Character.toChars(0x2019));
            case 0xd6 -> sb.append(Character.toChars(0xf7));
            case 0xd7 -> sb.append(Character.toChars(0x25ca));
            case 0xd8 -> sb.append(Character.toChars(0xff));
            // $D9-$FF: as in Mac OS Roman ($DB is the currency sign, as before Mac OS 8.5).
            case 0xd9 -> sb.append(Character.toChars(0x178));
            case 0xda -> sb.append(Character.toChars(0x2044));
            case 0xdb -> sb.append(Character.toChars(0xa4));
            case 0xdc -> sb.append(Character.toChars(0x2039));
            case 0xdd -> sb.append(Character.toChars(0x203a));
            case 0xde -> sb.append(Character.toChars(0xfb01));
            case 0xdf -> sb.append(Character.toChars(0xfb02));
            case 0xe0 -> sb.append(Character.toChars(0x2021));
            case 0xe1 -> sb.append(Character.toChars(0xb7));
            case 0xe2 -> sb.append(Character.toChars(0x201a));
            case 0xe3 -> sb.append(Character.toChars(0x201e));
            case 0xe4 -> sb.append(Character.toChars(0x2030));
            case 0xe5 -> sb.append(Character.toChars(0xc2));
            case 0xe6 -> sb.append(Character.toChars(0xca));
            case 0xe7 -> sb.append(Character.toChars(0xc1));
            case 0xe8 -> sb.append(Character.toChars(0xcb));
            case 0xe9 -> sb.append(Character.toChars(0xc8));
            case 0xea -> sb.append(Character.toChars(0xcd));
            case 0xeb -> sb.append(Character.toChars(0xce));
            case 0xec -> sb.append(Character.toChars(0xcf));
            case 0xed -> sb.append(Character.toChars(0xcc));
            case 0xee -> sb.append(Character.toChars(0xd3));
            case 0xef -> sb.append(Character.toChars(0xd4));
            case 0xf0 -> addClosedApple(sb);     // the Apple logo
            case 0xf1 -> sb.append(Character.toChars(0xd2));
            case 0xf2 -> sb.append(Character.toChars(0xda));
            case 0xf3 -> sb.append(Character.toChars(0xdb));
            case 0xf4 -> sb.append(Character.toChars(0xd9));
            case 0xf5 -> sb.append(Character.toChars(0x131));
            case 0xf6 -> sb.append(Character.toChars(0x2c6));
            case 0xf7 -> sb.append(Character.toChars(0x2dc));
            case 0xf8 -> sb.append(Character.toChars(0xaf));
            case 0xf9 -> sb.append(Character.toChars(0x2d8));
            case 0xfa -> sb.append(Character.toChars(0x2d9));
            case 0xfb -> sb.append(Character.toChars(0x2da));
            case 0xfc -> sb.append(Character.toChars(0xb8));
            case 0xfd -> sb.append(Character.toChars(0x2dd));
            case 0xfe -> sb.append(Character.toChars(0x2db));
            case 0xff -> sb.append(Character.toChars(0x2c7));
            default -> sb.append((char) ch);
        }
        return sb.toString();
    }

    /// Add the glyph(s) for a Closed Apple. This varies, as the Mac has a custom
    /// entry to include these glyphs.
    public static void addClosedApple(StringBuilder sb) {
        if (SystemUtils.IS_OS_MAC_OSX) {
            sb.append(Character.toChars(0xF8FF));
        }
        else {
            sb.append("CA");
        }
    }

    /// Add the glyph(s) for an Open Apple. This varies, as the Mac has a custom
    /// entry to include these glyphs.
    public static void addOpenApple(StringBuilder sb) {
        if (SystemUtils.IS_OS_MAC_OSX) {
            sb.append(Character.toChars(0xF8FF));
            sb.append(Character.toChars(0xF87F));
        }
        else {
            sb.append("OA");
        }
    }
}
