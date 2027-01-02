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
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * System 6 sounds ($D8/$0003) keep their samples in an rSoundSample resource and leave the
 * data fork empty. Made-up sounds in made-up resource forks.
 */
public class IigsResourceForkSoundTest {
	/** An rSoundSample body: format 0, pages, relative pitch, stereo channel, rate, samples. */
	private static byte[] soundSample(int rate, byte[] samples) {
		byte[] data = new byte[10 + samples.length];
		data[2] = (byte) ((samples.length + 255) / 256);
		data[8] = (byte) rate;
		data[9] = (byte) (rate >> 8);
		System.arraycopy(samples, 0, data, 10, samples.length);
		return data;
	}

	private static byte[] ramp(int length) {
		byte[] samples = new byte[length];
		for (int i = 0; i < length; i++) samples[i] = (byte) (1 + i % 255);
		return samples;
	}

	@Test
	public void systemSoundFromItsResourceFork() throws Exception {
		byte[] samples = ramp(600);
		byte[] fork = new ResourceForkFileFilterTest.Fork()
				.add(0x8014, 0x00018024L, 0, new byte[] { 1, 0, 0x0f, 0, 0, 0, 3, 'A', 'h', 'h' })
				.add(0x8024, 0x0f, 0, soundSample(11025, samples))
				.build();
		ProdosFileEntry entry = store(0x0003, new byte[0], fork);
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(IigsSoundFileFilter.class, filter);
		assertTrue(filter.getSuggestedFileName(entry).equalsIgnoreCase("Ahh.wav"));
		byte[] wav = filter.filter(entry);
		assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
		assertEquals(11025, intAt(wav, 24));
		assertEquals(samples.length, intAt(wav, 40));
		assertArrayEquals(samples, Arrays.copyOfRange(wav, 44, wav.length));
	}

	@Test
	public void theFirstSampleThatConvertsIsUsed() throws Exception {
		byte[] fork = new ResourceForkFileFilterTest.Fork()
				.add(0x8024, 1, 0, new byte[] { 1, 0, 1, 0, 0, 0, 0, 0, 0x11, 0x2b, 9 })	// format 1: not read
				.add(0x8024, 2, 0, soundSample(22050, ramp(10)))
				.build();
		IigsSoundFileFilter.Sound sound = IigsSoundFileFilter.readResourceFork(fork);
		assertNotNull(sound);
		assertEquals(22050, sound.sampleRate());
		assertEquals(10, sound.data().length);
	}

	@Test
	public void noSampleNoSound() throws Exception {
		byte[] fork = new ResourceForkFileFilterTest.Fork()
				.add(0x8014, 1, 0, new byte[] { 1, 0, 1, 0, 0, 0, 1, 'X' })
				.build();
		assertNull(IigsSoundFileFilter.readResourceFork(fork));
		assertNull(IigsSoundFileFilter.readResourceFork(new byte[] { 1, 2, 3 }));
		assertNull(IigsSoundFileFilter.readResourceFork(null));
		ProdosFileEntry entry = store(0x0003, new byte[0], fork);
		assertInstanceOf(BinaryFileFilter.class, entry.getSuggestedFilter());
	}

	@Test
	public void aDataForkSoundStillComesFirst() throws Exception {
		byte[] fork = new ResourceForkFileFilterTest.Fork()
				.add(0x8024, 1, 0, soundSample(8000, ramp(50)))
				.build();
		ProdosFileEntry entry = store(0x0000, ramp(300), fork);
		byte[] wav = entry.getSuggestedFilter().filter(entry);
		assertEquals(IigsSoundFileFilter.DEFAULT_SAMPLE_RATE, intAt(wav, 24));
		assertEquals(300, intAt(wav, 40));
	}

	private static ProdosFileEntry store(int auxtype, byte[] data, byte[] fork) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("snd.po", "SND",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "snd").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("Ahh");
		entry.setFiletype(0xd8);
		entry.setAuxiliaryType(auxtype);
		entry.setFileData(data, fork);
		return entry;
	}

	private static int intAt(byte[] data, int offset) {
		return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8
				| (data[offset + 2] & 0xff) << 16 | (data[offset + 3] & 0xff) << 24;
	}
}
