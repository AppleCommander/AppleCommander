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

import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;

import static org.junit.jupiter.api.Assertions.assertEquals;

/// IIgs text ($80-$FF) follows Mac OS Roman.
public class AppleCharacterSetIIgsTest {
    @Test
    public void accentedLettersAndPunctuation() {
        assertEquals("\u00c4", AppleCharacterSet.forIIGSChar(0x80));
        assertEquals("\u00e9", AppleCharacterSet.forIIGSChar(0x8e));
        assertEquals("\u00fc", AppleCharacterSet.forIIGSChar(0x9f));
        assertEquals("\u00aa", AppleCharacterSet.forIIGSChar(0xbb));
        assertEquals("\u00ba", AppleCharacterSet.forIIGSChar(0xbc));
        assertEquals("\ufb01", AppleCharacterSet.forIIGSChar(0xde));
        assertEquals("\u00c2", AppleCharacterSet.forIIGSChar(0xe5));
        assertEquals("\u02c7", AppleCharacterSet.forIIGSChar(0xff));
    }

    @Test
    public void asciiIsUnchanged() {
        assertEquals("A", AppleCharacterSet.forIIGSChar('A'));
        assertEquals("\n", AppleCharacterSet.forIIGSChar(0x0d));
    }

    /**
     * $80-$FF follow Mac OS Roman, the IIgs character set, except for three deliberate
     * choices: $CA (no-break space) is a plain space, $DB is the currency sign the IIgs had
     * (Mac OS 8.5 made it the euro), and $F0 (the Apple logo) is drawn as a closed apple.
     * Real Teach documents use $A5 for their bullets, which came out as middle dots.
     */
    @Test
    public void upperHalfFollowsMacOsRoman() {
        Charset macRoman = Charset.forName("x-MacRoman");
        for (int ch = 0x80; ch <= 0xff; ch++) {
            if (ch == 0xca || ch == 0xdb || ch == 0xf0) continue;
            String expected = new String(new byte[] { (byte) ch }, macRoman);
            assertEquals(expected, AppleCharacterSet.forIIGSChar(ch), String.format("$%02X", ch));
        }
        assertEquals("\u2022", AppleCharacterSet.forIIGSChar(0xa5), "bullet");
        assertEquals(" ", AppleCharacterSet.forIIGSChar(0xca));
        assertEquals("\u00a4", AppleCharacterSet.forIIGSChar(0xdb));
    }
}
