/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2003-2022 by Robert Greene and others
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
package com.webcodepro.applecommander.ui.swt;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.graphics.RGB;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercise the conversion SwtImage uses to save GIF files, which must be
 * indexed.  These tests build ImageData directly and need no display.
 */
public class SwtImageGifTest {
	private static final int[] APPLE_COLORS = {
		0x000000, 0xdd0033, 0x000099, 0xdd22dd, 0x007722, 0x555555, 0x2222ff, 0x66aaff,
		0x885500, 0xff6600, 0xaaaaaa, 0xff9988, 0x11dd00, 0xffff00, 0x44ff99, 0xffffff
	};

	private static ImageData directImage(int width, int height) {
		return new ImageData(width, height, 24, new PaletteData(0xff0000, 0x00ff00, 0x0000ff));
	}

	private static RGB rgbAt(ImageData data, int x, int y) {
		return data.palette.getRGB(data.getPixel(x, y));
	}

	@Test
	public void directImageCannotBeSavedAsGifAsIs() {
		ImageLoader loader = new ImageLoader();
		loader.data = new ImageData[] { directImage(4, 4) };
		assertThrows(Exception.class, () -> loader.save(new ByteArrayOutputStream(), SWT.IMAGE_GIF));
	}

	@Test
	public void fewColorsKeepEveryColorExactly() throws Exception {
		ImageData source = directImage(32, 20);
		for (int y = 0; y < source.height; y++) {
			for (int x = 0; x < source.width; x++) {
				source.setPixel(x, y, APPLE_COLORS[(x + y) % APPLE_COLORS.length]);
			}
		}
		ImageData indexed = SwtImage.toIndexed(source);
		assertEquals(8, indexed.depth);
		assertFalse(indexed.palette.isDirect);
		for (int y = 0; y < source.height; y++) {
			for (int x = 0; x < source.width; x++) {
				assertEquals(rgbAt(source, x, y), rgbAt(indexed, x, y));
			}
		}
		// And the GIF written from it reads back with the same colors.
		ImageLoader writer = new ImageLoader();
		writer.data = new ImageData[] { indexed };
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		writer.save(bytes, SWT.IMAGE_GIF);
		ImageData reread = new ImageLoader().load(new ByteArrayInputStream(bytes.toByteArray()))[0];
		assertEquals(source.width, reread.width);
		assertEquals(source.height, reread.height);
		for (int y = 0; y < source.height; y++) {
			for (int x = 0; x < source.width; x++) {
				assertEquals(rgbAt(source, x, y), rgbAt(reread, x, y));
			}
		}
	}

	@Test
	public void manyColorsMapToTheNearestFixedPaletteColor() {
		ImageData source = directImage(64, 64);
		for (int y = 0; y < source.height; y++) {
			for (int x = 0; x < source.width; x++) {
				source.setPixel(x, y, (x * 4) << 16 | (y * 4) << 8 | ((x + y) * 2));
			}
		}
		ImageData indexed = SwtImage.toIndexed(source);
		assertEquals(8, indexed.depth);
		assertFalse(indexed.palette.isDirect);
		for (int y = 0; y < source.height; y++) {
			for (int x = 0; x < source.width; x++) {
				RGB expected = rgbAt(source, x, y);
				RGB actual = rgbAt(indexed, x, y);
				assertTrue(Math.abs(expected.red - actual.red) <= 19, "red at " + x + "," + y);
				assertTrue(Math.abs(expected.green - actual.green) <= 19, "green at " + x + "," + y);
				assertTrue(Math.abs(expected.blue - actual.blue) <= 43, "blue at " + x + "," + y);
			}
		}
		ImageLoader writer = new ImageLoader();
		writer.data = new ImageData[] { indexed };
		writer.save(new ByteArrayOutputStream(), SWT.IMAGE_GIF);
	}

	@Test
	public void indexedImageIsUnchanged() {
		ImageData indexed = new ImageData(4, 4, 8, new PaletteData(new RGB(0, 0, 0), new RGB(255, 255, 255)));
		assertSame(indexed, SwtImage.toIndexed(indexed));
	}
}
