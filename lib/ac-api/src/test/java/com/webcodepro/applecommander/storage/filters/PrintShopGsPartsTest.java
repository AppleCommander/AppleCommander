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

import com.webcodepro.applecommander.storage.FileEntry;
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
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Print Shop GS patterns, borders, pixel shapes, one color full panels and letterheads
 * ($F8 files), built here from made-up bitmaps in the layouts the Print Shop GS disks use.
 */
public class PrintShopGsPartsTest {
	private static final int WHITE = 0xffffff, BLACK = 0x000000, RED = 0xff0000, BLUE = 0x0000ff;

	@Test
	public void onePattern() throws Exception {
		byte[] data = new byte[72];
		set(data, 0, 4, 0, 0);
		set(data, 0, 4, 29, 17);
		BufferedImage image = render(0xc311, data);
		assertEquals(60, image.getWidth());
		assertEquals(54, image.getHeight());
		assertBlock(image, 0, 0, 2, 3, BLACK);
		assertBlock(image, 1, 0, 2, 3, WHITE);
		assertBlock(image, 29, 17, 2, 3, BLACK);
	}

	@Test
	public void colorBorderTilesHoldTheirOwnPlanes() throws Exception {
		// A header, then three tiles (corner, top, left), each yellow, magenta and cyan planes.
		byte[] data = new byte[4 + 3 * 3 * 42];
		data[0] = (byte) 0xd4;
		data[1] = 0x0a;
		int tile = 3 * 42;
		set(data, 4 + tile + 42, 3, 0, 0);				// top side, magenta: red
		set(data, 4 + 2 * tile + 2 * 42, 3, 22, 13);	// left side, cyan: blue
		set(data, 4, 3, 5, 5);							// corner: yellow, magenta and cyan: black
		set(data, 4 + 42, 3, 5, 5);
		set(data, 4 + 84, 3, 5, 5);
		BufferedImage image = render(0xc322, data);
		assertEquals((23 * 3 + 4) * 2, image.getWidth());
		assertEquals(14 * 3, image.getHeight());
		assertBlock(image, 5, 5, 2, 3, BLACK);
		assertBlock(image, 25, 0, 2, 3, RED);
		assertBlock(image, 50 + 22, 13, 2, 3, BLUE);
		assertBlock(image, 23, 0, 2, 3, WHITE);			// the gap between tiles
	}

	@Test
	public void pixelShapesSideBySide() throws Exception {
		byte[] data = new byte[52];
		set(data, 0, 2, 13, 13);
		set(data, 28, 3, 20, 7);
		BufferedImage image = render(0xc317, data);
		assertEquals((14 + 2 + 21) * 2, image.getWidth());
		assertEquals(14 * 3, image.getHeight());
		assertBlock(image, 13, 13, 2, 3, BLACK);
		assertBlock(image, 16 + 20, 7, 2, 3, BLACK);
		assertBlock(image, 16 + 20, 8, 2, 3, WHITE);	// the short shape ends at row 8
	}

	@Test
	public void packedFullPanelAndLetterhead() throws Exception {
		byte[] panel = new byte[55 * 364];
		set(panel, 0, 55, 0, 0);
		set(panel, 0, 55, 439, 363);
		BufferedImage image = render(0xc314, packBits(panel));
		assertEquals(440, image.getWidth());
		assertEquals(364, image.getHeight());
		assertBlock(image, 0, 0, 1, 1, BLACK);
		assertBlock(image, 1, 0, 1, 1, WHITE);
		assertBlock(image, 439, 363, 1, 1, BLACK);

		byte[] letterhead = new byte[60 * 192];
		set(letterhead, 0, 60, 479, 100);
		image = render(0xc315, packBits(letterhead));
		assertEquals(480, image.getWidth());
		assertEquals(192, image.getHeight());
		assertBlock(image, 479, 100, 1, 1, BLACK);
		assertBlock(image, 479, 99, 1, 1, WHITE);
	}

	/**
	 * A color letterhead using blue (ink 1) and yellow (ink 4): the blue bitmap's first row
	 * is solid, the yellow bitmap's first byte too, so the first 8 pixels are green (5).
	 * The rest is zeros, written as a long run ($80 and a word count).
	 */
	@Test
	public void colorPanelAndLetterhead() throws Exception {
		int plane = 60 * 192;
		byte[] letterhead = {
				0x12,						// inks 1 and 4 (bit 0 is not an ink)
				(byte) 0xc5, (byte) 0xff,	// 60 bytes of $FF: the blue bitmap's first row
				(byte) 0x80, (byte) ((plane - 60) & 0xff), (byte) ((plane - 60) >> 8), 0x00,
				0x00, (byte) 0xff,			// one literal byte: the yellow bitmap's first byte
				(byte) 0x80, (byte) ((plane - 1) & 0xff), (byte) ((plane - 1) >> 8), 0x00,
		};
		BufferedImage image = render(0xc325, letterhead);
		assertEquals(480, image.getWidth());
		assertEquals(192, image.getHeight());
		assertBlock(image, 0, 0, 1, 1, 0x00ff00);
		assertBlock(image, 7, 0, 1, 1, 0x00ff00);
		assertBlock(image, 8, 0, 1, 1, BLUE);
		assertBlock(image, 479, 0, 1, 1, BLUE);
		assertBlock(image, 0, 1, 1, 1, WHITE);

		int panelPlane = 55 * 364;
		byte[] panel = {
				(byte) 0x80,				// black only
				(byte) 0x80, (byte) ((panelPlane - 1) & 0xff), (byte) ((panelPlane - 1) >> 8), 0x00,
				0x00, (byte) 0x01,			// the last pixel
		};
		image = render(0xc324, panel);
		assertEquals(440, image.getWidth());
		assertEquals(364, image.getHeight());
		assertBlock(image, 439, 363, 1, 1, BLACK);
		assertBlock(image, 438, 363, 1, 1, WHITE);
	}

	@Test
	public void shortOrUnknownPartsShowBytes() throws Exception {
		ProdosFileEntry shortBorder = store(0xc312, new byte[100]);
		assertShowsBytes(shortBorder);
		byte[] panel = packBits(new byte[55 * 364]);
		byte[] cut = new byte[panel.length / 2];
		System.arraycopy(panel, 0, cut, 0, cut.length);
		assertShowsBytes(store(0xc314, cut));
		// Settings are not drawn.
		assertInstanceOf(BinaryFileFilter.class, store(0xc340, new byte[566]).getSuggestedFilter());
		assertThrows(IllegalArgumentException.class, () -> new GraphicsFileFilter().setPrintShopPart(0xc340));
		// A color panel that names no ink, or whose bitmaps stop short, shows its bytes.
		assertShowsBytes(store(0xc324, new byte[10000]));
		assertShowsBytes(store(0xc325, new byte[] { 0x02, (byte) 0x80, 0x10, 0x00, 0x00 }));
		// A font whose glyph lies past the end of the file shows its bytes.
		byte[] font = font();
		font[192 + 2 * ('A' - 32)] = (byte) 0xff;
		font[193 + 2 * ('A' - 32)] = 0x7f;
		assertShowsBytes(store(0xc316, font));
	}

	@Test
	public void fontSheet() throws Exception {
		BufferedImage image = render(0xc316, font());
		// Cells are the widest (10) and tallest (14) glyph plus 2, in rows of 16 from '!'.
		assertEquals(16 * 12, image.getWidth());
		assertEquals(6 * 16, image.getHeight());
		int a = 'A' - 33;		// cell of 'A': column 0, row 2
		int left = a % 16 * 12 + 1, top = a / 16 * 16 + 1;
		assertBlock(image, left, top, 1, 1, BLACK);			// top-left pixel of 'A'
		assertBlock(image, left + 9, top + 11, 1, 1, BLACK);	// bottom-right pixel of 'A'
		assertBlock(image, left + 1, top, 1, 1, WHITE);
		int comma = ',' - 33;	// a descender: 14 rows
		assertBlock(image, comma % 16 * 12 + 1 + 2, comma / 16 * 16 + 1 + 13, 1, 1, BLACK);
	}

	/** A font with 'A' (10x12: its corners set), ',' (3x14: its last row set) and an empty '!'. */
	private static byte[] font() {
		byte[] font = new byte[0x17e + 24 + 14];
		int a = 'A' - 32, comma = ',' - 32;
		font[a] = 10;
		font[96 + a] = 12;
		font[192 + 2 * a] = (byte) 0x7e;
		font[193 + 2 * a] = 0x01;
		font[comma] = 3;
		font[96 + comma] = 14;
		font[192 + 2 * comma] = (byte) (0x7e + 24);
		font[193 + 2 * comma] = 0x01;
		set(font, 0x17e, 2, 0, 0);
		set(font, 0x17e, 2, 9, 11);
		set(font, 0x17e + 24, 1, 2, 13);
		return font;
	}

	// ----- Builders

	/** Set pixel (x, y) of a bitmap at {@code offset}, {@code bytesPerRow} bytes a row. */
	private static void set(byte[] data, int offset, int bytesPerRow, int x, int y) {
		data[offset + y * bytesPerRow + x / 8] |= (byte) (0x80 >> (x % 8));
	}

	/** Pack with PackBits: runs of 3 or more equal bytes, literals of up to 128 bytes. */
	private static byte[] packBits(byte[] data) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		int i = 0;
		while (i < data.length) {
			int run = 1;
			while (i + run < data.length && run < 128 && data[i + run] == data[i]) run++;
			if (run >= 3) {
				out.write(257 - run);
				out.write(data[i]);
				i += run;
			} else {
				int start = i;
				while (i < data.length && i - start < 128
						&& !(i + 2 < data.length && data[i] == data[i + 1] && data[i] == data[i + 2])) i++;
				out.write(i - start - 1);
				out.write(data, start, i - start);
			}
		}
		return out.toByteArray();
	}

	private static ProdosFileEntry store(int auxtype, byte[] data) throws Exception {
		BlockDevice device = new ProdosOrderedBlockDevice(
				DataBufferSource.create(800 * 1024, "parts.po").get(), BlockDevice.STANDARD_BLOCK_SIZE);
		ProdosFormatDisk disk = (ProdosFormatDisk) ProdosFormatDisk.create("parts.po", "PARTS", device)[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("PART");
		entry.setFiletype(0xf8);
		entry.setAuxiliaryType(auxtype);
		entry.setFileData(data);
		return entry;
	}

	private static BufferedImage render(int auxtype, byte[] data) throws Exception {
		FileEntry entry = store(auxtype, data);
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(GraphicsFileFilter.class, filter);
		assertTrue(((GraphicsFileFilter) filter).isPrintShopPartMode());
		byte[] png = filter.filter(entry);
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
		assertNotNull(image, "no image was produced");
		return image;
	}

	private static void assertShowsBytes(FileEntry entry) {
		byte[] output = entry.getSuggestedFilter().filter(entry);
		assertArrayEquals(new BinaryFileFilter().filter(entry), output);
		assertFalse(new String(output, StandardCharsets.ISO_8859_1).startsWith("\u0089PNG"));
	}

	private static void assertBlock(BufferedImage image, int x, int y, int width, int height, int expected) {
		for (int dy = 0; dy < height; dy++) {
			for (int dx = 0; dx < width; dx++) {
				int actual = image.getRGB(x * width + dx, y * height + dy) & 0xffffff;
				assertEquals(expected, actual, String.format("block %d,%d: expected %06x, got %06x",
						x, y, expected, actual));
			}
		}
	}
}
