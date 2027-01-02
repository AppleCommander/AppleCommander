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

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Super Hi-Res 640 mode: each byte holds four 2-bit pixels, and each pixel position draws
 * from its own quarter of the palette (bits 7-6 from colors 8-11, bits 5-4 from 12-15,
 * bits 3-2 from 0-3, bits 1-0 from 4-7). Fill mode (320 mode) repeats the last color drawn
 * for color 0. The screens are built here.
 */
public class SuperHires640ModeTest {
	/** Sixteen distinct colors, so a pixel drawn from the wrong palette entry shows. */
	private static final int[] PALETTE = {
		0x000, 0x111, 0x222, 0x333, 0x444, 0x555, 0x666, 0x777,
		0x888, 0x999, 0xaaa, 0xbbb, 0xccc, 0xddd, 0xeee, 0xfff
	};

	@Test
	public void eachPixelPositionUsesItsOwnPaletteQuarter() throws Exception {
		byte[] screen = screen(0x80);	// 640 mode, palette 0
		// Line 0, first byte: pixels with values 0, 1, 2, 3 (binary 00 01 10 11).
		screen[0] = (byte) 0b00_01_10_11;
		// Line 0, second byte: all four pixels have value 3.
		screen[1] = (byte) 0b11_11_11_11;

		BufferedImage image = render(screen);

		assertEquals(640, image.getWidth());
		int[] expectedFirstByte = { 8 + 0, 12 + 1, 0 + 2, 4 + 3 };
		int[] expectedSecondByte = { 8 + 3, 12 + 3, 0 + 3, 4 + 3 };
		for (int x = 0; x < 4; x++) {
			assertEquals(rgb(PALETTE[expectedFirstByte[x]]), at(image, x, 0), "pixel " + x);
			assertEquals(rgb(PALETTE[expectedSecondByte[x]]), at(image, 4 + x, 0), "pixel " + (4 + x));
		}
	}

	@Test
	public void fillModeRepeatsTheLastColorForColorZero() throws Exception {
		byte[] screen = screen(0x20);	// 320 mode with fill, palette 0
		// Line 0: pixel values 5, 0, 0, 9 (two pixels per byte).
		screen[0] = (byte) 0x50;
		screen[1] = (byte) 0x09;

		BufferedImage image = render(screen);

		// A 320 mode pixel covers 2x2 image pixels.
		assertEquals(rgb(PALETTE[5]), at(image, 0, 0));
		assertEquals(rgb(PALETTE[5]), at(image, 2, 0), "color 0 repeats the previous color");
		assertEquals(rgb(PALETTE[5]), at(image, 4, 0), "and again");
		assertEquals(rgb(PALETTE[9]), at(image, 6, 0));
	}

	@Test
	public void fillModeIsIgnoredIn640Mode() throws Exception {
		byte[] screen = screen(0xa0);	// 640 mode with the fill bit set, palette 0
		// Line 0: the first byte is four pixels of value 0, drawn from entries 8, 12, 0 and 4;
		// the second byte draws entries 11, 15, 3 and 7.
		screen[0] = (byte) 0x00;
		screen[1] = (byte) 0xff;

		BufferedImage image = render(screen);

		int[] expected = { 8, 12, 0, 4, 11, 15, 3, 7 };
		for (int x = 0; x < expected.length; x++) {
			assertEquals(rgb(PALETTE[expected[x]]), at(image, x, 0), "pixel " + x);
		}
	}

	@Test
	public void paletteSelectIn640Mode() throws Exception {
		byte[] screen = screen(0x81);	// 640 mode, palette 1
		for (int i = 0; i < 16; i++) {	// palette 1 is palette 0 in reverse order
			screen[0x7e20 + i * 2] = (byte) PALETTE[15 - i];
			screen[0x7e20 + i * 2 + 1] = (byte) (PALETTE[15 - i] >> 8);
		}
		screen[0] = (byte) 0b00_01_10_11;

		BufferedImage image = render(screen);

		int[] entries = { 8 + 0, 12 + 1, 0 + 2, 4 + 3 };
		for (int x = 0; x < 4; x++) {
			assertEquals(rgb(PALETTE[15 - entries[x]]), at(image, x, 0), "pixel " + x);
		}
	}

	/** A 32K screen with every line using the given SCB and palette 0 set to PALETTE. */
	private static byte[] screen(int scb) {
		byte[] screen = new byte[32768];
		for (int y = 0; y < 200; y++) {
			screen[0x7d00 + y] = (byte) scb;
		}
		for (int i = 0; i < 16; i++) {
			screen[0x7e00 + i * 2] = (byte) PALETTE[i];
			screen[0x7e00 + i * 2 + 1] = (byte) (PALETTE[i] >> 8);
		}
		return screen;
	}

	private static BufferedImage render(byte[] screen) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("pictures.po", "PICTURES",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "pictures").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("PICTURE");
		entry.setFiletype("PIC");
		entry.setAuxiliaryType(0x0000);
		entry.setFileData(screen);
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(GraphicsFileFilter.class, filter);
		byte[] png = filter.filter(entry);
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
		assertNotNull(image);
		return image;
	}

	private static int rgb(int word) {
		return ((word >> 8) & 0xf) << 20 | ((word >> 4) & 0xf) << 12 | (word & 0xf) << 4;
	}

	private static int at(BufferedImage image, int x, int y) {
		return image.getRGB(x, y) & 0xffffff;
	}
}
