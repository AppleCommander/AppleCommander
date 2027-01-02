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
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.storage.os.dos33.DosFileEntry;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Lo-res and double lo-res screens and Print Shop graphics, built here as synthetic
 * files, stored on in-memory DOS 3.3 and ProDOS disks and rendered through the
 * suggested filter.
 */
public class LoresAndPrintShopPictureTest {
	/** Lo-res colors by lo-res color number. */
	private static final int[] LORES = {
			0x000000, 0xff0000, 0x000080, 0xff00ff,	// black, magenta, dark blue, purple
			0x008000, 0x808080, 0x0000a0, 0x0000ff,	// dark green, gray1, medium blue, light blue
			0x800000, 0xff8000, 0x808080, 0xff80c0,	// brown, orange, gray2, pink
			0x00ff00, 0xffff00, 0x00c080, 0xffffff	// green, yellow, aqua, white
	};

	/** The lo-res color of block (x, y) in the test pattern. */
	private static int pattern(int x, int y) {
		return (x + y * 3) & 0xf;
	}

	// ----- Lo-res

	@Test
	public void testLoresOnDos() throws Exception {
		BufferedImage image = renderDos(0x0400, loresPage(40, LoresAndPrintShopPictureTest::pattern, false));
		assertEquals(280, image.getWidth());
		assertEquals(192, image.getHeight());
		int[][] blocks = { {0,0}, {1,0}, {0,1}, {39,0}, {5,16}, {39,47}, {17,23}, {22,24} };
		for (int[] b : blocks) {
			assertBlock(image, b[0], b[1], 7, 4, LORES[pattern(b[0], b[1])]);
		}
	}

	@Test
	public void testLoresOnProdosWithoutScreenHole() throws Exception {
		byte[] page = loresPage(40, LoresAndPrintShopPictureTest::pattern, false);
		byte[] data = java.util.Arrays.copyOf(page, GraphicsFileFilter.LORES_PAGE_MINIMUM);
		BufferedImage image = renderProdos("BIN", 0x0400, data);
		assertBlock(image, 39, 47, 7, 4, LORES[pattern(39, 47)]);
		assertBlock(image, 12, 30, 7, 4, LORES[pattern(12, 30)]);
	}

	@Test
	public void testLoresKnownBytes() throws Exception {
		// Row 0 byte 0 = $D2: upper block color 2 (dark blue), lower block color 13 (yellow).
		// Row 8 starts at $28, row 1 at $80.
		byte[] page = new byte[1024];
		page[0x00] = (byte) 0xd2;
		page[0x28] = (byte) 0x9f;	// row 8: white over orange
		page[0x80 + 39] = 0x01;		// row 1, column 39: magenta over black
		BufferedImage image = renderDos(0x0400, page);
		assertBlock(image, 0, 0, 7, 4, 0x000080);
		assertBlock(image, 0, 1, 7, 4, 0xffff00);
		assertBlock(image, 0, 16, 7, 4, 0xffffff);
		assertBlock(image, 0, 17, 7, 4, 0xff8000);
		assertBlock(image, 39, 2, 7, 4, 0xff0000);
		assertBlock(image, 39, 3, 7, 4, 0x000000);
	}

	// ----- Double lo-res

	@Test
	public void testDoubleLores() throws Exception {
		BufferedImage image = renderProdos("BIN", 0x0400, doubleLores(LoresAndPrintShopPictureTest::pattern));
		assertEquals(560, image.getWidth());
		assertEquals(384, image.getHeight());
		int[][] blocks = { {0,0}, {1,0}, {2,0}, {3,1}, {78,47}, {79,47}, {40,20}, {41,33} };
		for (int[] b : blocks) {
			assertBlock(image, b[0], b[1], 7, 8, LORES[pattern(b[0], b[1])]);
		}
	}

	@Test
	public void testDoubleLoresAuxiliaryNibbleIsRotated() throws Exception {
		// Auxiliary byte $21 at row 0: stored nibbles 1 and 2 show as colors 2 and 4.
		byte[] data = new byte[2048];
		data[0] = 0x21;
		data[1024] = 0x21;		// main memory: colors 1 and 2 as stored
		BufferedImage image = renderDos(0x0400, data);
		assertBlock(image, 0, 0, 7, 8, LORES[2]);
		assertBlock(image, 0, 1, 7, 8, LORES[4]);
		assertBlock(image, 1, 0, 7, 8, LORES[1]);
		assertBlock(image, 1, 1, 7, 8, LORES[2]);
	}

	// ----- Print Shop

	@Test
	public void testPrintShopOnDos() throws Exception {
		byte[] data = printShopPlane((x, y) -> (x + y) % 5 == 0);
		BufferedImage image = renderDos(0x5800, data);
		assertEquals(176, image.getWidth());
		assertEquals(156, image.getHeight());
		int[][] points = { {0,0}, {1,0}, {4,1}, {87,51}, {86,51}, {43,7}, {44,6} };
		for (int[] p : points) {
			int expected = (p[0] + p[1]) % 5 == 0 ? 0x000000 : 0xffffff;
			assertBlock(image, p[0], p[1], 2, 3, expected);
		}
	}

	@Test
	public void testPrintShopOnProdosBinary() throws Exception {
		byte[] data = new byte[572];
		data[0] = (byte) 0x80;		// pixel 0,0
		data[11 * 51 + 10] = 0x01;	// pixel 87,51
		BufferedImage image = renderProdos("BIN", 0x5800, data);
		assertBlock(image, 0, 0, 2, 3, 0x000000);
		assertBlock(image, 1, 0, 2, 3, 0xffffff);
		assertBlock(image, 87, 51, 2, 3, 0x000000);
		assertBlock(image, 86, 51, 2, 3, 0xffffff);
	}

	@Test
	public void testPrintShopGsOneColor() throws Exception {
		byte[] data = printShopPlane((x, y) -> x == y);
		BufferedImage image = renderProdos(0xf8, 0xc313, data);
		assertBlock(image, 10, 10, 2, 3, 0x000000);
		assertBlock(image, 11, 10, 2, 3, 0xffffff);
	}

	@Test
	public void testPrintShopGsColor() throws Exception {
		// Ink index yellow*4 + magenta*2 + cyan; pixel x on row 0 takes ink x % 8.
		byte[] yellow = printShopPlane((x, y) -> y == 0 && (x % 8 & 4) != 0);
		byte[] magenta = printShopPlane((x, y) -> y == 0 && (x % 8 & 2) != 0);
		byte[] cyan = printShopPlane((x, y) -> y == 0 && (x % 8 & 1) != 0);
		byte[] data = new byte[572 * 3];
		System.arraycopy(yellow, 0, data, 0, 572);
		System.arraycopy(magenta, 0, data, 572, 572);
		System.arraycopy(cyan, 0, data, 1144, 572);
		BufferedImage image = renderProdos(0xf8, 0xc323, data);
		int[] inks = { 0xffffff, 0x0000ff, 0xff0000, 0xcc00cc, 0xffff00, 0x00ff00, 0xff6600, 0x000000 };
		for (int x = 0; x < 16; x++) {
			assertBlock(image, x, 0, 2, 3, inks[x % 8]);
		}
		assertBlock(image, 7, 1, 2, 3, 0xffffff);
	}

	// ----- Routing and damaged files

	@Test
	public void testOtherBinariesAreNotPictures() throws Exception {
		// The same lengths at other addresses, and other lengths at the picture addresses.
		assertInstanceOf(BinaryFileFilter.class, storeDos(0x0800, new byte[1024]).getSuggestedFilter());
		assertInstanceOf(BinaryFileFilter.class, storeDos(0x0400, new byte[1000]).getSuggestedFilter());
		assertInstanceOf(BinaryFileFilter.class, storeDos(0x0400, new byte[1500]).getSuggestedFilter());
		assertInstanceOf(BinaryFileFilter.class, storeDos(0x0300, new byte[572]).getSuggestedFilter());
		assertInstanceOf(BinaryFileFilter.class, storeDos(0x5800, new byte[576]).getSuggestedFilter());
		assertInstanceOf(BinaryFileFilter.class, storeProdos("BIN", 0x2000, new byte[572]).getSuggestedFilter());
		assertInstanceOf(BinaryFileFilter.class, storeProdos("BIN", 0x0800, new byte[2048]).getSuggestedFilter());
		assertInstanceOf(BinaryFileFilter.class, storeProdos(0xf8, 0x1234, new byte[572]).getSuggestedFilter());
		// Hires is still found by length alone.
		FileFilter hires = storeProdos("BIN", 0x2000, new byte[8192]).getSuggestedFilter();
		assertInstanceOf(GraphicsFileFilter.class, hires);
		assertTrue(((GraphicsFileFilter) hires).isHiresColorMode());
	}

	@Test
	public void testRoutedModes() throws Exception {
		assertTrue(graphics(storeDos(0x0400, new byte[1024])).isLoresMode());
		assertTrue(graphics(storeDos(0x0400, new byte[2048])).isDoubleLoresMode());
		assertTrue(graphics(storeDos(0x5800, new byte[572])).isPrintShopMode());
		assertTrue(graphics(storeProdos("BIN", 0x0400, new byte[1020])).isLoresMode());
		assertTrue(graphics(storeProdos("BIN", 0x0400, new byte[2040])).isDoubleLoresMode());
		assertTrue(graphics(storeProdos(0xf8, 0xc323, new byte[1716])).isPrintShopColorMode());
	}

	@Test
	public void testTruncatedFilesShowBytes() throws Exception {
		// A Print Shop GS color graphic with one plane only, and modes forced on short files.
		ProdosFileEntry shortColor = storeProdos(0xf8, 0xc323, printShopPlane((x, y) -> true));
		assertShowsBytes(shortColor, shortColor.getSuggestedFilter());
		ProdosFileEntry shortFile = storeProdos("BIN", 0x0400, new byte[300]);
		for (int mode : new int[] { GraphicsFileFilter.MODE_LORES, GraphicsFileFilter.MODE_DOUBLE_LORES,
				GraphicsFileFilter.MODE_PRINT_SHOP, GraphicsFileFilter.MODE_PRINT_SHOP_COLOR }) {
			GraphicsFileFilter filter = new GraphicsFileFilter();
			filter.setMode(mode);
			assertShowsBytes(shortFile, filter);
		}
		GraphicsFileFilter filter = new GraphicsFileFilter();
		filter.setMode(GraphicsFileFilter.MODE_DOUBLE_LORES);
		assertShowsBytes(storeProdos("BIN", 0x0400, new byte[1024]), filter);
	}

	// ----- Builders

	private interface Pixel {
		boolean set(int x, int y);
	}

	private interface Color {
		int at(int x, int y);
	}

	/**
	 * A lo-res page holding the given colors.  For an auxiliary page of double lo-res,
	 * each color is stored rotated right one bit (the display rotates it back).
	 */
	private static byte[] loresPage(int columns, Color color, boolean auxiliary) {
		byte[] page = new byte[1024];
		for (int row = 0; row < 24; row++) {
			int rowOffset = (row & 7) * 0x80 + (row >> 3) * 0x28;
			for (int column = 0; column < columns; column++) {
				int upper = color.at(column, row * 2);
				int lower = color.at(column, row * 2 + 1);
				if (auxiliary) {
					upper = rotateRight(upper);
					lower = rotateRight(lower);
				}
				page[rowOffset + column] = (byte) (upper | (lower << 4));
			}
		}
		return page;
	}

	private static int rotateRight(int nibble) {
		return (nibble >> 1) | ((nibble & 1) << 3);
	}

	/** A double lo-res file: the auxiliary page (even columns) then the main page (odd columns). */
	private static byte[] doubleLores(Color color) {
		byte[] aux = loresPage(40, (x, y) -> color.at(x * 2, y), true);
		byte[] main = loresPage(40, (x, y) -> color.at(x * 2 + 1, y), false);
		byte[] data = new byte[2048];
		System.arraycopy(aux, 0, data, 0, 1024);
		System.arraycopy(main, 0, data, 1024, 1024);
		return data;
	}

	private static byte[] printShopPlane(Pixel pixel) {
		byte[] plane = new byte[572];
		for (int y = 0; y < 52; y++) {
			for (int x = 0; x < 88; x++) {
				if (pixel.set(x, y)) {
					plane[y * 11 + x / 8] |= (byte) (0x80 >> (x % 8));
				}
			}
		}
		return plane;
	}

	// ----- Disk and image helpers

	private static DosFileEntry storeDos(int address, byte[] data) throws Exception {
		DosFormatDisk disk = DosFormatDisk.create("pictures.do", new OrderedTrackSectorDevice(
				DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "pictures").get(), SectorOrder.DOS))[0];
		DosFileEntry entry = disk.createFile();
		entry.setFilename("PICTURE");
		entry.setFiletype("B");
		entry.setAddress(address);
		entry.setFileData(data);
		return entry;
	}

	private static ProdosFormatDisk prodosDisk() {
		return ProdosFormatDisk.create("pictures.po", "PICTURES",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "pictures").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
	}

	private static ProdosFileEntry storeProdos(String filetype, int auxtype, byte[] data) throws Exception {
		ProdosFileEntry entry = prodosDisk().createFile();
		entry.setFilename("PICTURE");
		entry.setFiletype(filetype);
		entry.setAuxiliaryType(auxtype);
		entry.setFileData(data);
		return entry;
	}

	private static ProdosFileEntry storeProdos(int filetype, int auxtype, byte[] data) throws Exception {
		ProdosFileEntry entry = prodosDisk().createFile();
		entry.setFilename("PICTURE");
		entry.setFiletype(filetype);
		entry.setAuxiliaryType(auxtype);
		entry.setFileData(data);
		return entry;
	}

	private static GraphicsFileFilter graphics(FileEntry entry) {
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(GraphicsFileFilter.class, filter);
		return (GraphicsFileFilter) filter;
	}

	private static BufferedImage renderDos(int address, byte[] data) throws Exception {
		return render(storeDos(address, data));
	}

	private static BufferedImage renderProdos(String filetype, int auxtype, byte[] data) throws Exception {
		return render(storeProdos(filetype, auxtype, data));
	}

	private static BufferedImage renderProdos(int filetype, int auxtype, byte[] data) throws Exception {
		return render(storeProdos(filetype, auxtype, data));
	}

	private static BufferedImage render(FileEntry entry) throws Exception {
		byte[] png = graphics(entry).filter(entry);
		assertNotNull(png);
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
		assertNotNull(image, "no image was produced");
		return image;
	}

	/** A damaged file shows the binary filter's hex dump, not an image or an exception. */
	private static void assertShowsBytes(FileEntry entry, FileFilter filter) {
		byte[] output = filter.filter(entry);
		assertArrayEquals(new BinaryFileFilter().filter(entry), output);
		String text = new String(output, StandardCharsets.ISO_8859_1);
		assertFalse(text.startsWith("\u0089PNG"), "a damaged file should not produce an image");
	}

	/** Every image pixel of block (x, y), drawn width by height image pixels, has the color. */
	private static void assertBlock(BufferedImage image, int x, int y, int width, int height, int expected) {
		for (int dy = 0; dy < height; dy++) {
			for (int dx = 0; dx < width; dx++) {
				int actual = image.getRGB(x * width + dx, y * height + dy) & 0xffffff;
				assertEquals(expected, actual, String.format("block %d,%d (image %d,%d): expected %06x, got %06x",
						x, y, x * width + dx, y * height + dy, expected, actual));
			}
		}
	}
}
