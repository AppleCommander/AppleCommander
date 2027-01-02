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

import static org.junit.jupiter.api.Assertions.*;

/// The BASIC view lists machine code kept after an Applesoft program after the listing.
public class BASICCodeAfterProgramTest {
    private static String list(byte... tail) {
        // 10 CALL 2070, the end link, then the tail; loaded at $0801.
        byte[] head = { 0x0b, 0x08, 0x0a, 0x00, (byte) 0x8c, '2', '0', '7', '0', 0, 0, 0 };
        byte[] data = new byte[head.length + tail.length];
        System.arraycopy(head, 0, data, 0, head.length);
        System.arraycopy(tail, 0, data, head.length, tail.length);
        ApplesoftConverter converter = new ApplesoftConverter(DataBuffer.wrap(data), 0x801);
        NavigableTextView.TextBuilder builder = new NavigableTextView.TextBuilder();
        converter.generate(new BASICView.BASICEventHandler(builder, false));
        BASICView.addCodeAfterProgram(builder, converter.codeAfterProgram());
        return builder.getText();
    }

    @Test
    public void codeIsListedUnderABlankLine() {
        String text = list((byte) 0xa9, (byte) 0xc1, (byte) 0x20, (byte) 0xed, (byte) 0xfd, (byte) 0x60);
        assertTrue(text.startsWith("10  CALL 2070\n\n; 6 bytes after the end of the program, at $080D"), text);
        assertTrue(text.contains("\n080D- A9 C1"), text);
        assertFalse(text.contains("\r"), text);
    }

    @Test
    public void noCodeLeavesTheListingAsItWas() {
        assertEquals("10  CALL 2070\n", list());
        assertEquals("10  CALL 2070\n", list((byte) 0, (byte) 0, (byte) 0));
    }
}
