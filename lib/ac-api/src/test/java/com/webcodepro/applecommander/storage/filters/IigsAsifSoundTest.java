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
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** ASIF instruments ($D8/$0002), made up here in the layout SoundSmith writes. */
public class IigsAsifSoundTest {
	private static byte[] wave(int length) {
		byte[] w = new byte[length];
		for (int i = 0; i < length; i++) w[i] = (byte) (0x40 + i % 128);
		return w;
	}

	/** FORM ASIF with NAME, WAVE (one sample at location 0) and INST chunks. */
	private static byte[] asif(long rateValue, byte[] wave, int pages) {
		return asif(rateValue, wave, 0, pages);
	}

	/** FORM ASIF with NAME, WAVE (one sample at the given page of the wave) and INST chunks. */
	private static byte[] asif(long rateValue, byte[] wave, int location, int pages) {
		ByteArrayOutputStream waveChunk = new ByteArrayOutputStream();
		waveChunk.write(4);
		waveChunk.writeBytes("TEST".getBytes(StandardCharsets.US_ASCII));
		little(waveChunk, wave.length, 2);
		little(waveChunk, 1, 2);
		little(waveChunk, location, 2);
		little(waveChunk, pages, 2);
		little(waveChunk, rateValue, 4);
		little(waveChunk, rateValue, 4);
		waveChunk.writeBytes(wave);
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		body.writeBytes("ASIF".getBytes(StandardCharsets.US_ASCII));
		chunk(body, "NAME", new byte[] { 4, 'T', 'E', 'S', 'T' });
		chunk(body, "WAVE", waveChunk.toByteArray());
		chunk(body, "INST", new byte[62]);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		chunk(out, "FORM", body.toByteArray());
		return out.toByteArray();
	}

	@Test
	public void instrumentToWav() throws Exception {
		byte[] w = wave(600);
		w[300] = 0;		// the DOC stops at a zero byte
		ProdosFileEntry entry = store(asif(8363, w, 3));
		assertInstanceOf(IigsSoundFileFilter.class, entry.getSuggestedFilter());
		byte[] wav = entry.getSuggestedFilter().filter(entry);
		assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
		assertEquals(8363, intAt(wav, 24));
		assertEquals(300, intAt(wav, 40));
		assertArrayEquals(Arrays.copyOfRange(w, 0, 300), Arrays.copyOfRange(wav, 44, wav.length));
	}

	@Test
	public void sizeInPagesAndFixedRate() {
		IigsSoundFileFilter.Sound sound = IigsSoundFileFilter.read(asif(22050L << 16, wave(600), 1), 1);
		assertNotNull(sound);
		assertEquals(22050, sound.sampleRate());
		assertEquals(256, sound.data().length);	// one page
		sound = IigsSoundFileFilter.read(asif(5, wave(100), 0), 1);
		assertEquals(IigsSoundFileFilter.DEFAULT_SAMPLE_RATE, sound.sampleRate());
	}

	@Test
	public void sampleLocationIsInPages() {
		// A 512-byte wave: a page of $40, then a page of $60. The sample is page 1, one page long.
		byte[] w = new byte[512];
		Arrays.fill(w, 0, 256, (byte) 0x40);
		Arrays.fill(w, 256, 512, (byte) 0x60);
		IigsSoundFileFilter.Sound sound = IigsSoundFileFilter.read(asif(8363, w, 1, 1), 1);
		assertNotNull(sound);
		assertEquals(8363, sound.sampleRate());
		byte[] expected = new byte[256];
		Arrays.fill(expected, (byte) 0x60);
		assertArrayEquals(expected, sound.data());
	}

	@Test
	public void notAnInstrument() throws Exception {
		assertInstanceOf(BinaryFileFilter.class, store(wave(500)).getSuggestedFilter());	// raw bytes
		byte[] cut = Arrays.copyOf(asif(8363, wave(600), 3), 40);
		assertFalse(IigsSoundFileFilter.isAsif(cut));
		assertInstanceOf(BinaryFileFilter.class, store(cut).getSuggestedFilter());
	}

	private static ProdosFileEntry store(byte[] data) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("asif.po", "ASIF",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "asif").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("STRINGS");
		entry.setFiletype(0xd8);
		entry.setAuxiliaryType(0x0002);
		entry.setFileData(data);
		return entry;
	}

	private static void chunk(ByteArrayOutputStream out, String id, byte[] body) {
		out.writeBytes(id.getBytes(StandardCharsets.US_ASCII));
		for (int s = 24; s >= 0; s -= 8) out.write((body.length >> s) & 0xff);
		out.writeBytes(body);
		if ((body.length & 1) != 0) out.write(0);
	}

	private static void little(ByteArrayOutputStream out, long value, int bytes) {
		for (int i = 0; i < bytes; i++) out.write((int) (value >> (8 * i)) & 0xff);
	}

	private static int intAt(byte[] data, int offset) {
		return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8
				| (data[offset + 2] & 0xff) << 16 | (data[offset + 3] & 0xff) << 24;
	}
}
