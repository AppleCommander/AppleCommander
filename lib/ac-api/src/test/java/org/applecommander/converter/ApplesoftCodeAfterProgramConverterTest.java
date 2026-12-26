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
package org.applecommander.converter;

import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/// The converter the desktop BASIC views use reports where the program ends, and gives the
/// machine code kept after it as the exported listing shows it.
public class ApplesoftCodeAfterProgramConverterTest {
    /// 10 CALL 2070, the end link, then the given bytes; loaded at $0801.
    static byte[] program(byte... tail) {
        byte[] line = { (byte) 0x8c, '2', '0', '7', '0', 0 };   // CALL 2070
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int next = 0x801 + 4 + line.length;
        out.writeBytes(new byte[] { (byte) next, (byte) (next >> 8), 10, 0 });
        out.writeBytes(line);
        out.writeBytes(new byte[] { 0, 0 });
        out.writeBytes(tail);
        return out.toByteArray();
    }

    @Test
    public void codeAfterTheProgramIsGivenAfterGenerate() {
        // $080D: LDA #$C1, JSR $FDED, RTS
        ApplesoftConverter converter = new ApplesoftConverter(DataBuffer.wrap(program(
                (byte) 0xa9, (byte) 0xc1, (byte) 0x20, (byte) 0xed, (byte) 0xfd, (byte) 0x60)), 0x801);
        assertEquals(-1, converter.getProgramEnd());
        assertEquals("", converter.codeAfterProgram());

        converter.generate(new ApplesoftConverterTest.BasicText());
        assertEquals(12, converter.getProgramEnd());
        String code = converter.codeAfterProgram();
        assertTrue(code.startsWith("; 6 bytes after the end of the program, at $080D, shown as 6502 code:"), code);
        assertTrue(code.contains("080D- A9 C1"), code);
        assertTrue(code.contains("0812- 60"), code);
    }

    @Test
    public void nothingOrZerosAfterTheProgramGiveNothing() {
        for (byte[] data : new byte[][] { program(), program((byte) 0, (byte) 0) }) {
            ApplesoftConverter converter = new ApplesoftConverter(DataBuffer.wrap(data), 0x801);
            converter.generate(new ApplesoftConverterTest.BasicText());
            assertEquals(12, converter.getProgramEnd());
            assertEquals("", converter.codeAfterProgram());
        }
    }
}
