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
package org.applecommander.javafx.content.view;

import org.applecommander.converter.ApplesoftConverter;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/// Bytes hidden after a BASIC line are listed in hexadecimal, as a comment, instead of
/// a placeholder.
public class BASICHiddenBytesTest {
    @Test
    public void fewBytesStayOnTheLine() {
        assertEquals("  [1 hidden byte: EE]", BASICView.BASICEventHandler.hiddenBytesText(new byte[] { (byte) 0xee }));
        assertEquals("  [3 hidden bytes: 00 7F FF]",
                BASICView.BASICEventHandler.hiddenBytesText(new byte[] { 0x00, 0x7f, (byte) 0xff }));
    }

    @Test
    public void manyBytesAreListedInRowsOfSixteen() {
        byte[] data = new byte[18];
        for (int i = 0; i < data.length; i++) data[i] = (byte) i;
        assertEquals("  [18 hidden bytes:\n"
                + "    +0000: 00 01 02 03 04 05 06 07 08 09 0A 0B 0C 0D 0E 0F\n"
                + "    +0010: 10 11]", BASICView.BASICEventHandler.hiddenBytesText(data));
    }

    @Test
    public void listingShowsHiddenBytesAsComment() {
        // 10 PRINT 1, three hidden bytes, 20 END.
        byte[] program = {
                0x0b, 0x08, 0x0a, 0x00, (byte) 0xba, 0x31, 0x00, (byte) 0xaa, (byte) 0xbb, (byte) 0xcc,
                0x11, 0x08, 0x14, 0x00, (byte) 0x80, 0x00,
                0x00, 0x00 };
        NavigableTextView.TextBuilder builder = new NavigableTextView.TextBuilder();
        new ApplesoftConverter(DataBuffer.wrap(program), 0x801)
                .generate(new BASICView.BASICEventHandler(builder, false));
        assertEquals("10  PRINT 1  [3 hidden bytes: AA BB CC]\n20  END \n", builder.getText());
        assertEquals(List.of(NavigableTextView.TextKind.KEYWORD, NavigableTextView.TextKind.COMMENT,
                NavigableTextView.TextKind.KEYWORD), List.copyOf(builder.getColoredRanges().values()));
    }
}
