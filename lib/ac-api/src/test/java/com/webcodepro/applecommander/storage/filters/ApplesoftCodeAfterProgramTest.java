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

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Machine code kept after the end of an Applesoft program is listed after it. */
public class ApplesoftCodeAfterProgramTest {
	/** 10 CALL 2070, the end link, then the given bytes; loaded at $0801. */
	private static byte[] program(byte... tail) {
		byte[] line = { (byte) 0x8c, '2', '0', '7', '0', 0 };	// CALL 2070
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		int next = 0x801 + 4 + line.length;
		out.writeBytes(new byte[] { (byte) next, (byte) (next >> 8), 10, 0 });
		out.writeBytes(line);
		out.writeBytes(new byte[] { 0, 0 });
		out.writeBytes(tail);
		return out.toByteArray();
	}

	private static String list(byte[] data) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("basic.po", "BASIC",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "basic").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("STARTUP");
		entry.setFiletype(0xfc);
		entry.setAuxiliaryType(0x0801);
		entry.setFileData(data);
		return new String(new ApplesoftFileFilter().filter(entry), StandardCharsets.ISO_8859_1);
	}

	@Test
	public void codeAfterTheProgramIsListed() throws Exception {
		// $080D: LDA #$C1, JSR $FDED, RTS
		String text = list(program((byte) 0xa9, (byte) 0xc1, (byte) 0x20, (byte) 0xed, (byte) 0xfd, (byte) 0x60));
		assertTrue(text.startsWith("10  CALL 2070"), text);
		assertTrue(text.contains("; 6 bytes after the end of the program, at $080D, shown as 6502 code:"), text);
		assertTrue(text.contains("080D- A9 C1"), text);
		assertTrue(text.contains("0812- 60"), text);
	}

	@Test
	public void nothingOrZerosAfterTheProgramAddNothing() throws Exception {
		assertEquals("10  CALL 2070", list(program()).strip());
		assertEquals("10  CALL 2070", list(program((byte) 0, (byte) 0, (byte) 0)).strip());
	}
}
