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

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** SynthLAB wave banks ($D8/$0004), made up here in the layout of the SynthLAB disk's banks. */
public class IigsWaveBankTest {
	private static final int SILENCE = IigsSoundFileFilter.DEFAULT_SAMPLE_RATE / 10;

	/** A bank with two waves: "Kick" (page $D0, 512 bytes of $41) and "~Loop" (page $10, 256 of $62). */
	private static byte[] bank() {
		byte[] b = new byte[IigsSoundFileFilter.SYNTHLAB_BANK_SIZE];
		System.arraycopy("WAVE".getBytes(StandardCharsets.US_ASCII), 0, b, 0, 4);
		b[0x18] = 2;
		entry(b, 0, "Kick", 0xd0, 1);
		entry(b, 1, "~Loop", 0x10, 0);
		entry(b, 2, "Unused", 0x00, 1);		// past the count: not converted
		Arrays.fill(b, 0x900 + 0xd0 * 256, 0x900 + 0xd2 * 256, (byte) 0x41);
		Arrays.fill(b, 0x900 + 0x10 * 256, 0x900 + 0x11 * 256, (byte) 0x62);
		return b;
	}

	private static void entry(byte[] b, int index, String name, int page, int sizeCode) {
		int e = 0x100 + 32 * index;
		b[e] = (byte) name.length();
		System.arraycopy(name.getBytes(StandardCharsets.US_ASCII), 0, b, e + 1, name.length());
		b[e + 0x11] = (byte) page;
		b[e + 0x13] = (byte) sizeCode;
	}

	@Test
	public void wavesInTurnWithSilence() throws Exception {
		ProdosFileEntry entry = store(bank());
		assertInstanceOf(IigsSoundFileFilter.class, entry.getSuggestedFilter());
		byte[] wav = entry.getSuggestedFilter().filter(entry);
		assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
		assertEquals(IigsSoundFileFilter.DEFAULT_SAMPLE_RATE, intAt(wav, 24));
		assertEquals(512 + SILENCE + 256 + SILENCE, intAt(wav, 40));
		assertEquals(0x41, wav[44] & 0xff);
		assertEquals(0x41, wav[44 + 511] & 0xff);
		assertEquals(0x80, wav[44 + 512] & 0xff);
		assertEquals(0x62, wav[44 + 512 + SILENCE] & 0xff);
	}

	@Test
	public void notABank() throws Exception {
		assertNull(IigsSoundFileFilter.readWaveBank(new byte[100]));
		byte[] b = bank();
		b[0] = 'X';
		assertNull(IigsSoundFileFilter.readWaveBank(b));
		assertInstanceOf(BinaryFileFilter.class, store(b).getSuggestedFilter());
		b = bank();
		b[0x18] = 0;
		assertNull(IigsSoundFileFilter.readWaveBank(b));
		b = bank();
		b[0x100 + 0x13] = 9;		// no such wave size
		assertNull(IigsSoundFileFilter.readWaveBank(b));
	}

	private static ProdosFileEntry store(byte[] data) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("bank.po", "BANK",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "bank").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("Synth.wav");
		entry.setFiletype(0xd8);
		entry.setAuxiliaryType(0x0004);
		entry.setFileData(data);
		return entry;
	}

	private static int intAt(byte[] data, int offset) {
		return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8
				| (data[offset + 2] & 0xff) << 16 | (data[offset + 3] & 0xff) << 24;
	}
}
