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
package com.webcodepro.applecommander.storage.filters;

import org.applecommander.disassembler.api.mos6502.InstructionSet6502;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** An instruction cut off by the end of a file is shown as data, never with bytes past the end. */
public class DisassemblyEndOfFileTest {
	private static String[] lines(byte... data) {
		return DisassemblyFileFilter.using(InstructionSet6502.for6502()).disassemble(data, 0x300).lines().toArray(String[]::new);
	}

	@Test
	public void cutOffInstructionIsData() {
		// JSR $FC58, then LDA absolute with one of its two address bytes missing.
		String[] lines = lines((byte) 0x20, (byte) 0x58, (byte) 0xfc, (byte) 0xad, (byte) 0x10);
		assertEquals(2, lines.length);
		assertTrue(lines[0].startsWith("0300- 20 58 FC"), lines[0]);
		assertTrue(lines[1].startsWith("0303- AD 10    "), lines[1]);
		assertTrue(lines[1].contains(".BYTE $AD,$10"), lines[1]);
		assertFalse(lines[1].contains("LDA"), lines[1]);
	}

	@Test
	public void wholeLastInstructionIsUnchanged() {
		String[] lines = lines((byte) 0xa9, (byte) 0xc1, (byte) 0x60);
		assertEquals(2, lines.length);
		assertTrue(lines[0].contains("LDA"), lines[0]);
		assertTrue(lines[1].startsWith("0302- 60"), lines[1]);
		assertTrue(lines[1].contains("RTS"), lines[1]);
	}
}
