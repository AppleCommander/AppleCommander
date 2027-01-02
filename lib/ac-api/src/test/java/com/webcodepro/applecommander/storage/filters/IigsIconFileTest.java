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
 * IIgs icon files (ICN, $CA), built here in the layout of the File Type Note: a 26-byte
 * header, then records of a length, an 80-byte path and name, a type and auxiliary type,
 * a large and a small icon (type, size, height, width, image, mask).
 */
public class IigsIconFileTest {

	/** Two records whose large icons differ in size; the second is taller than the first. */
	@Test
	public void iconsOfDifferentSizesDraw() throws Exception {
		ByteArrayOutputStream file = new ByteArrayOutputStream();
		file.write(new byte[26], 0, 26);
		record(file, 0x8000, 4, 2, (byte) 0x1f);	// color: pixel 0 is 1, pixel 1 is $F
		record(file, 0x0000, 8, 6, (byte) 0x0f);	// black and white: black, then white
		file.write(new byte[2], 0, 2);			// a zero length ends the file
		BufferedImage image = render(file.toByteArray());
		assertEquals(4 + 2 + 8, image.getWidth());
		assertEquals(6 + 2 + 6, image.getHeight());
		assertEquals(0xff0000, rgb(image, 0, 0));		// color 1, the left pixel (high bits)
		assertEquals(0xffffff, rgb(image, 1, 0));		// color $F
		assertEquals(0xffffff, rgb(image, 0, 3));		// below the short icon: page
		assertEquals(0x000000, rgb(image, 6, 5));		// the tall icon's last row
		assertEquals(0xffffff, rgb(image, 7, 5));
	}

	@Test
	public void notAnIconFileShowsBytes() throws Exception {
		byte[] data = new byte[200];
		data[26] = 100;		// a record length that does not match its icons
		FileEntry entry = store(data);
		assertInstanceOf(BinaryFileFilter.class, entry.getSuggestedFilter());
		assertFalse(GraphicsFileFilter.isQuickDraw2IconFile(data));
		byte[] output = new GraphicsFileFilter() {{ setMode(MODE_QUICKDRAW2_ICON); }}.filter(entry);
		assertArrayEquals(new BinaryFileFilter().filter(entry), output);
		assertFalse(new String(output, StandardCharsets.ISO_8859_1).startsWith("\u0089PNG"));
	}

	/** A record whose large icon is width x height of one byte value, and a 2x1 small icon. */
	private static void record(ByteArrayOutputStream out, int type, int width, int height, byte fill) {
		ByteArrayOutputStream r = new ByteArrayOutputStream();
		r.write(new byte[80], 0, 80);	// path and name patterns
		r.write(new byte[4], 0, 4);		// file type, auxiliary type
		icon(r, type, width, height, fill);
		icon(r, type, 2, 1, fill);
		int length = 2 + r.size();
		out.write(length & 0xff);
		out.write(length >> 8);
		out.writeBytes(r.toByteArray());
	}

	private static void icon(ByteArrayOutputStream out, int type, int width, int height, byte fill) {
		int size = height * (1 + (width - 1) / 2);
		for (int v : new int[] { type, size, height, width }) {
			out.write(v & 0xff);
			out.write(v >> 8);
		}
		for (int i = 0; i < size; i++) out.write(fill);
		for (int i = 0; i < size; i++) out.write(0xff);	// mask
	}

	private static ProdosFileEntry store(byte[] data) throws Exception {
		BlockDevice device = new ProdosOrderedBlockDevice(
				DataBufferSource.create(800 * 1024, "icons.po").get(), BlockDevice.STANDARD_BLOCK_SIZE);
		ProdosFormatDisk disk = (ProdosFormatDisk) ProdosFormatDisk.create("icons.po", "ICONS", device)[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("FINDER.ICONS");
		entry.setFiletype(0xca);
		entry.setFileData(data);
		return entry;
	}

	private static BufferedImage render(byte[] data) throws Exception {
		FileEntry entry = store(data);
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(GraphicsFileFilter.class, filter);
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(filter.filter(entry)));
		assertNotNull(image, "no image was produced");
		return image;
	}

	private static int rgb(BufferedImage image, int x, int y) {
		return image.getRGB(x, y) & 0xffffff;
	}
}
