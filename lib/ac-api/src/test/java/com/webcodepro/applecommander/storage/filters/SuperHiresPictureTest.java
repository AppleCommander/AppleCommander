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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercise the super hires picture formats with synthetic pictures built here:
 * gradient pixels and known palettes, stored on an in-memory ProDOS disk and
 * rendered through the suggested filter.
 */
public class SuperHiresPictureTest {
	/** A 320 mode test pattern: 20 pixel wide color bands that shift by one color each line. */
	private static final IntBinaryOperator BANDS = (x, y) -> ((x / 20) + y) & 0xf;

	@Test
	public void testPackedScreenStillRenders() throws Exception {	// PNT $C0/$0001
		BufferedImage image = render("PNT", 0x0001, packBytes(screen()));
		assertScreen(image);
	}

	@Test
	public void testScreenStillRenders() throws Exception {	// PIC $C1/$0000
		BufferedImage image = render("PIC", 0x0000, screen());
		assertScreen(image);
	}

	@Test
	public void testApplePreferred320() throws Exception {	// PNT $C0/$0002
		byte[] pixels = pixels320(160, 200, BANDS);
		int[] modes = new int[200];
		for (int y=100; y<200; y++) modes[y] = 0x01;		// second color table
		byte[] file = applePreferred(0x0000, 320, new int[][] { paletteA(), paletteB() }, modes, pixels, 160, null);
		BufferedImage image = render("PNT", 0x0002, file);
		assertEquals(640, image.getWidth());
		assertEquals(400, image.getHeight());
		int[][] points = { {0,0}, {25,0}, {319,99}, {160,100}, {7,150}, {319,199} };
		for (int[] p : points) {
			int[] palette = p[1] < 100 ? paletteA() : paletteB();
			int expected = rgb(palette[BANDS.applyAsInt(p[0], p[1])]);
			assertPixel320(image, p[0], p[1], expected);
		}
	}

	@Test
	public void testApplePreferred640() throws Exception {
		// A 640 mode palette that repeats its four colors in each group of four, so
		// every pixel column gives the same colors whatever group it draws from.
		int[] base = { 0x000, 0xf00, 0x0f0, 0xfff };
		int[] palette = new int[16];
		for (int i=0; i<16; i++) palette[i] = base[i & 3];
		byte[] pixels = new byte[160 * 200];
		for (int y=0; y<200; y++) {
			for (int c=0; c<160; c++) {
				pixels[y * 160 + c] = (byte) (c * 7 + y * 3);
			}
		}
		int[] modes = new int[200];
		java.util.Arrays.fill(modes, 0x80);
		byte[] file = applePreferred(0x0080, 640, new int[][] { palette }, modes, pixels, 160, null);
		BufferedImage image = render("PNT", 0x0002, file);
		assertEquals(640, image.getWidth());
		assertEquals(400, image.getHeight());
		int[][] points = { {0,0}, {1,0}, {2,0}, {3,0}, {321,77}, {639,199} };
		for (int[] p : points) {
			int value = pixels[p[1] * 160 + p[0] / 4] & 0xff;
			int index = (value >> (6 - 2 * (p[0] % 4))) & 3;
			int expected = rgb(base[index]);
			assertEquals(expected, at(image, p[0], p[1] * 2), at(p));
			assertEquals(expected, at(image, p[0], p[1] * 2 + 1), at(p));
		}
	}

	@Test
	public void testApplePreferredNarrow() throws Exception {
		// 100 pixels by 30 lines in 320 mode: 50 bytes a line
		byte[] pixels = pixels320(50, 30, BANDS);
		byte[] file = applePreferred(0x0000, 100, new int[][] { paletteA() }, new int[30], pixels, 50, null);
		BufferedImage image = render("PNT", 0x0002, file);
		assertEquals(200, image.getWidth());
		assertEquals(60, image.getHeight());
		assertPixel320(image, 0, 0, rgb(paletteA()[0]));
		assertPixel320(image, 99, 29, rgb(paletteA()[BANDS.applyAsInt(99, 29)]));
	}

	@Test
	public void testApplePreferredMultiPalette() throws Exception {
		IntBinaryOperator pattern = (x, y) -> (x / 20) & 0xf;
		byte[] pixels = pixels320(160, 200, pattern);
		int[][] linePalettes = new int[200][];
		for (int y=0; y<200; y++) linePalettes[y] = linePalette(y);
		byte[] file = applePreferred(0x0000, 320, new int[][] { new int[16] }, new int[200], pixels, 160, linePalettes);
		BufferedImage image = render("PNT", 0x0002, file);
		assertEquals(640, image.getWidth());
		assertEquals(400, image.getHeight());
		int[][] points = { {0,0}, {45,1}, {300,17}, {160,100}, {319,199} };
		for (int[] p : points) {
			assertPixel320(image, p[0], p[1], rgb(linePalette(p[1])[pattern.applyAsInt(p[0], p[1])]));
		}
	}

	@Test
	public void testApplePreferredWithoutMainBlockShowsNothing() throws Exception {
		ByteArrayOutputStream file = new ByteArrayOutputStream();
		writeBlock(file, "NOTE", new byte[] { 1, 2, 3 });
		ProdosFileEntry entry = store("PNT", 0x0002, file.toByteArray());
		assertEquals(0, entry.getSuggestedFilter().filter(entry).length);
	}

	@Test
	public void testPaintworks() throws Exception {	// PNT $C0/$0000
		IntBinaryOperator pattern = (x, y) -> ((x / 20) + (y / 25)) & 0xf;
		byte[] header = new byte[0x222];
		int[] palette = paletteA();
		for (int i=0; i<16; i++) putWord(header, i * 2, palette[i]);
		putWord(header, 0x20, 0x0003);					// background color
		for (int i=0x22; i<0x222; i++) header[i] = (byte) 0xaa;	// patterns
		byte[] packed = packBytes(pixels320(160, 396, pattern));
		byte[] file = new byte[header.length + packed.length];
		System.arraycopy(header, 0, file, 0, header.length);
		System.arraycopy(packed, 0, file, header.length, packed.length);
		BufferedImage image = render("PNT", 0x0000, file);
		assertEquals(640, image.getWidth());
		assertEquals(792, image.getHeight());
		int[][] points = { {0,0}, {100,24}, {100,25}, {319,200}, {5,395}, {319,395} };
		for (int[] p : points) {
			assertPixel320(image, p[0], p[1], rgb(palette[pattern.applyAsInt(p[0], p[1])]));
		}
	}

	@Test
	public void testPacked3200() throws Exception {	// PNT $C0/$0004
		byte[] data = brooks3200();
		BufferedImage packed = render("PNT", 0x0004, packBytes(data));
		assertEquals(640, packed.getWidth());
		assertEquals(400, packed.getHeight());
		int[][] points = { {0,0}, {33,1}, {200,64}, {160,100}, {319,199} };
		for (int[] p : points) {
			assertPixel320(packed, p[0], p[1], rgb(linePalette(p[1])[BANDS.applyAsInt(p[0], p[1])]));
		}
		// Same picture as the unpacked $C1/$0002 file
		BufferedImage unpacked = render("PIC", 0x0002, data);
		for (int y=0; y<400; y+=7) {
			for (int x=0; x<640; x+=5) {
				assertEquals(at(unpacked, x, y), at(packed, x, y));
			}
		}
	}

	@Test
	public void testPacked3200AsUserType() throws Exception {	// $F1/$0004, as DreamGrafix saves it
		byte[] data = brooks3200();
		BufferedImage packed = render(0xf1, 0x0004, packBytes(data));
		BufferedImage unpacked = render("PIC", 0x0002, data);
		assertEquals(640, packed.getWidth());
		assertEquals(400, packed.getHeight());
		for (int y=0; y<400; y+=7) {
			for (int x=0; x<640; x+=5) {
				assertEquals(at(unpacked, x, y), at(packed, x, y));
			}
		}
	}

	@Test
	public void testUserTypeThatIsNotA3200PictureIsNotOne() throws Exception {
		byte[] longer = java.util.Arrays.copyOf(brooks3200(), 38401);
		assertFalse(store(0xf1, 0x0004, packBytes(longer)).getSuggestedFilter() instanceof GraphicsFileFilter);
		byte[] shorter = java.util.Arrays.copyOf(brooks3200(), 38399);
		assertFalse(store(0xf1, 0x0004, packBytes(shorter)).getSuggestedFilter() instanceof GraphicsFileFilter);
		// A stream that ends inside a run
		assertFalse(store(0xf1, 0x0004, new byte[] { 0x05, 0x01 }).getSuggestedFilter() instanceof GraphicsFileFilter);
		// Another $F1 auxiliary type
		assertFalse(store(0xf1, 0x0000, packBytes(brooks3200())).getSuggestedFilter() instanceof GraphicsFileFilter);
	}

	@Test
	public void testPackedScreenWithFourByteRepeat() throws Exception {
		// Line 0 is one "repeat the next 4 bytes" run: $A7 is 40 times 12 34 56 78 (160 bytes).
		byte[] screen = new byte[32768];
		for (int i=0; i<16; i++) putWord(screen, 0x7e00 + i * 2, paletteA()[i]);
		ByteArrayOutputStream file = new ByteArrayOutputStream();
		file.write(new byte[] { (byte) 0xa7, 0x12, 0x34, 0x56, 0x78 });
		file.write(packBytes(java.util.Arrays.copyOfRange(screen, 160, screen.length)));
		BufferedImage image = render("PNT", 0x0001, file.toByteArray());
		for (int x=0; x<320; x++) {
			assertPixel320(image, x, 0, rgb(paletteA()[1 + x % 8]));
		}
		assertPixel320(image, 0, 1, rgb(paletteA()[0]));
	}

	@Test
	public void testDamagedPackedScreenShowsNothing() throws Exception {
		// One literal byte is announced but the file ends: the stream cannot be unpacked.
		ProdosFileEntry entry = store("PNT", 0x0001, new byte[] { 0x00 });
		assertEquals(0, entry.getSuggestedFilter().filter(entry).length);
	}

	@Test
	public void testShortPackedScreenDrawsWhatItHas() throws Exception {
		// Two bytes of $11 and nothing else: the rest of the screen, palettes included, is zero.
		BufferedImage image = render("PNT", 0x0001, new byte[] { 0x41, 0x11 });
		assertEquals(640, image.getWidth());
		assertEquals(400, image.getHeight());
		assertPixel320(image, 0, 0, 0x000000);
		assertPixel320(image, 319, 199, 0x000000);
	}

	@Test
	public void testApplePreferredOddWidth() throws Exception {
		// 5 pixels a line in 320 mode are 3 bytes; the sixth (pad) pixel is not drawn.
		byte[] pixels = { 0x12, 0x34, 0x50 };
		byte[] file = applePreferred(0x0000, 5, new int[][] { paletteA() }, new int[1], pixels, 3, null);
		BufferedImage image = render("PNT", 0x0002, file);
		assertEquals(10, image.getWidth());
		assertEquals(2, image.getHeight());
		for (int x=0; x<5; x++) {
			assertPixel320(image, x, 0, rgb(paletteA()[x + 1]));
		}
	}

	@Test
	public void testApplePreferredOddWidth640() throws Exception {
		// 5 pixels a line in 640 mode are 2 bytes; the three pad pixels are not drawn.
		int[] base = { 0x000, 0xf00, 0x0f0, 0xfff };
		int[] palette = new int[16];
		for (int i=0; i<16; i++) palette[i] = base[i & 3];
		byte[] pixels = { (byte) 0b01_10_11_01, (byte) 0b10_00_00_00 };
		byte[] file = applePreferred(0x0080, 5, new int[][] { palette }, new int[] { 0x80 }, pixels, 2, null);
		BufferedImage image = render("PNT", 0x0002, file);
		assertEquals(5, image.getWidth());
		assertEquals(2, image.getHeight());
		int[] expected = { 1, 2, 3, 1, 2 };
		for (int x=0; x<5; x++) {
			assertEquals(rgb(base[expected[x]]), at(image, x, 0), "pixel " + x);
			assertEquals(rgb(base[expected[x]]), at(image, x, 1), "pixel " + x);
		}
	}

	// ----- Picture builders

	/** A 32K screen: BANDS pixels, palette A for lines 0-99 and B for lines 100-199. */
	private static byte[] screen() {
		byte[] screen = new byte[32768];
		byte[] pixels = pixels320(160, 200, BANDS);
		System.arraycopy(pixels, 0, screen, 0, pixels.length);
		for (int y=100; y<200; y++) screen[0x7d00 + y] = 0x01;
		for (int i=0; i<16; i++) {
			putWord(screen, 0x7e00 + i * 2, paletteA()[i]);
			putWord(screen, 0x7e20 + i * 2, paletteB()[i]);
		}
		return screen;
	}

	private static void assertScreen(BufferedImage image) {
		assertEquals(640, image.getWidth());
		assertEquals(400, image.getHeight());
		int[][] points = { {0,0}, {25,0}, {319,99}, {160,100}, {319,199} };
		for (int[] p : points) {
			int[] palette = p[1] < 100 ? paletteA() : paletteB();
			assertPixel320(image, p[0], p[1], rgb(palette[BANDS.applyAsInt(p[0], p[1])]));
		}
	}

	/** A 38400 byte 3200 color picture: BANDS pixels, then line palettes stored 15 down to 0. */
	private static byte[] brooks3200() {
		byte[] data = new byte[38400];
		byte[] pixels = pixels320(160, 200, BANDS);
		System.arraycopy(pixels, 0, data, 0, pixels.length);
		for (int y=0; y<200; y++) {
			int[] palette = linePalette(y);
			for (int i=0; i<16; i++) {
				putWord(data, 32000 + y * 32 + (15 - i) * 2, palette[i]);
			}
		}
		return data;
	}

	/** 320 mode pixel bytes; the left pixel of each byte is the high nibble. */
	private static byte[] pixels320(int bytesPerLine, int lines, IntBinaryOperator color) {
		byte[] pixels = new byte[bytesPerLine * lines];
		for (int y=0; y<lines; y++) {
			for (int c=0; c<bytesPerLine; c++) {
				int left = color.applyAsInt(c * 2, y);
				int right = color.applyAsInt(c * 2 + 1, y);
				pixels[y * bytesPerLine + c] = (byte) ((left << 4) | right);
			}
		}
		return pixels;
	}

	private static byte[] applePreferred(int masterMode, int pixelsPerLine, int[][] colorTables,
			int[] lineModes, byte[] pixels, int bytesPerLine, int[][] linePalettes) throws IOException {
		ByteArrayOutputStream main = new ByteArrayOutputStream();
		writeWord(main, masterMode);
		writeWord(main, pixelsPerLine);
		writeWord(main, colorTables.length);
		for (int[] table : colorTables) {
			for (int color : table) writeWord(main, color);
		}
		writeWord(main, lineModes.length);
		byte[][] packedLines = new byte[lineModes.length][];
		for (int y=0; y<lineModes.length; y++) {
			byte[] line = new byte[bytesPerLine];
			System.arraycopy(pixels, y * bytesPerLine, line, 0, bytesPerLine);
			packedLines[y] = packBytes(line);
			writeWord(main, packedLines[y].length);
			writeWord(main, lineModes[y]);
		}
		for (byte[] packed : packedLines) main.write(packed);
		ByteArrayOutputStream file = new ByteArrayOutputStream();
		writeBlock(file, "MAIN", main.toByteArray());
		if (linePalettes != null) {
			ByteArrayOutputStream multi = new ByteArrayOutputStream();
			writeWord(multi, linePalettes.length);
			for (int[] palette : linePalettes) {
				for (int color : palette) writeWord(multi, color);
			}
			writeBlock(file, "MULTIPAL", multi.toByteArray());
		}
		writeBlock(file, "NOTE", "synthetic".getBytes(StandardCharsets.US_ASCII));
		return file.toByteArray();
	}

	private static void writeBlock(ByteArrayOutputStream out, String name, byte[] data) throws IOException {
		byte[] nameBytes = name.getBytes(StandardCharsets.US_ASCII);
		int length = 4 + 1 + nameBytes.length + data.length;
		writeWord(out, length & 0xffff);
		writeWord(out, length >>> 16);
		out.write(nameBytes.length);
		out.write(nameBytes);
		out.write(data);
	}

	/**
	 * A small PackBytes encoder: runs of 8 or more use the "4 times" form, runs of
	 * 3 to 64 the repeat form, and everything else goes out as literals.
	 */
	static byte[] packBytes(byte[] data) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		int i = 0;
		while (i < data.length) {
			int run = 1;
			while (i + run < data.length && run < 256 && data[i + run] == data[i]) run++;
			if (run >= 8) {
				int quads = Math.min(run / 4, 64);
				out.write(0xc0 | (quads - 1));
				out.write(data[i]);
				i += quads * 4;
			} else if (run >= 3) {
				out.write(0x40 | (run - 1));
				out.write(data[i]);
				i += run;
			} else {
				int start = i;
				int length = 0;
				while (i < data.length && length < 64) {
					if (length > 0 && i + 2 < data.length && data[i] == data[i + 1] && data[i] == data[i + 2]) break;
					i++;
					length++;
				}
				out.write(length - 1);
				out.write(data, start, length);
			}
		}
		return out.toByteArray();
	}

	// ----- Palettes and colors

	private static int[] paletteA() {
		int[] palette = new int[16];
		for (int i=0; i<16; i++) palette[i] = (i << 8) | ((15 - i) << 4) | ((i * 7) & 0xf);
		return palette;
	}

	private static int[] paletteB() {
		int[] palette = new int[16];
		for (int i=0; i<16; i++) palette[i] = ((15 - i) << 8) | (i << 4) | 0x5;
		return palette;
	}

	private static int[] linePalette(int y) {
		int[] palette = new int[16];
		for (int i=0; i<16; i++) palette[i] = ((y & 0xf) << 8) | (i << 4) | ((y >> 4) & 0xf);
		return palette;
	}

	/** The RGB AppleCommander draws for a IIgs color word ($0RGB). */
	private static int rgb(int word) {
		return ((word >> 8) & 0xf) << 20 | ((word >> 4) & 0xf) << 12 | (word & 0xf) << 4;
	}

	// ----- Disk and image helpers

	private static ProdosFileEntry store(String filetype, int auxtype, byte[] data) throws Exception {
		ProdosFileEntry entry = createFile();
		entry.setFiletype(filetype);
		entry.setAuxiliaryType(auxtype);
		entry.setFileData(data);
		return entry;
	}

	/** Store a file by its file type number, for types without a name (such as $F1). */
	private static ProdosFileEntry store(int filetype, int auxtype, byte[] data) throws Exception {
		ProdosFileEntry entry = createFile();
		entry.setFiletype((long) filetype);
		entry.setAuxiliaryType(auxtype);
		entry.setFileData(data);
		return entry;
	}

	private static ProdosFileEntry createFile() throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("pictures.po", "PICTURES",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "pictures").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("PICTURE");
		return entry;
	}

	private static BufferedImage render(int filetype, int auxtype, byte[] data) throws Exception {
		return render(store(filetype, auxtype, data));
	}

	private static BufferedImage render(String filetype, int auxtype, byte[] data) throws Exception {
		return render(store(filetype, auxtype, data));
	}

	private static BufferedImage render(ProdosFileEntry entry) throws Exception {
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(GraphicsFileFilter.class, filter);
		byte[] png = filter.filter(entry);
		assertNotNull(png);
		assertTrue(png.length > 0, "no image was produced");
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
		assertNotNull(image);
		return image;
	}

	/** A 320 mode pixel covers 2x2 image pixels. */
	private static void assertPixel320(BufferedImage image, int x, int y, int expected) {
		String where = String.format("pixel %d,%d", x, y);
		assertEquals(expected, at(image, x * 2, y * 2), where);
		assertEquals(expected, at(image, x * 2 + 1, y * 2), where);
		assertEquals(expected, at(image, x * 2, y * 2 + 1), where);
		assertEquals(expected, at(image, x * 2 + 1, y * 2 + 1), where);
	}

	private static int at(BufferedImage image, int x, int y) {
		return image.getRGB(x, y) & 0xffffff;
	}

	private static String at(int[] p) {
		return String.format("pixel %d,%d", p[0], p[1]);
	}

	private static void putWord(byte[] data, int offset, int value) {
		data[offset] = (byte) value;
		data[offset + 1] = (byte) (value >> 8);
	}

	private static void writeWord(ByteArrayOutputStream out, int value) {
		out.write(value & 0xff);
		out.write((value >> 8) & 0xff);
	}
}
