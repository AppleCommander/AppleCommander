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

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Apple IIgs word processor documents ($50) through the suggested filter:
 * AppleWorks GS ($50/$8010) and Teach ($50/$5445), built here.
 */
public class IIgsWordProcessorFileFilterTest {
	@Test
	public void appleWorksGSBodyText() throws Exception {
		byte[] gwp = new Awgs()
				.body(paragraph("Dear Pat", 0x09, "Lee ", 0x02, 0x01, "caf", 0x8e, 0x02, 0x00, ","),
					  paragraph("Second line"))
				.header(paragraph(""))
				.footer(paragraph("Page ", 0x05))
				.build();
		ProdosFileEntry entry = store(0x8010, gwp);
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(AppleWorksGSWordProcessorFileFilter.class, filter);
		assertEquals("Dear Pat\tLee café,\nSecond line\n", text(filter.filter(entry)));
		assertEquals("LETTER.txt", filter.getSuggestedFileName(entry));
	}

	@Test
	public void appleWorksGSInTextCodes() throws Exception {
		// font change $0014, size 24, color 5, then "A", the date and the time
		byte[] gwp = new Awgs()
				.body(paragraph(0x01, 0x14, 0x00, 0x03, 0x18, 0x04, 0x05, "A", 0x06, 0x07))
				.header(paragraph(""))
				.footer(paragraph(""))
				.build();
		ProdosFileEntry entry = store(0x8010, gwp);
		assertEquals("A[Date][Time]\n", text(entry.getSuggestedFilter().filter(entry)));
	}

	@Test
	public void appleWorksGSCutInFooterKeepsBody() throws Exception {
		byte[] gwp = letter();
		ProdosFileEntry entry = store(0x8010, Arrays.copyOf(gwp, gwp.length - 10));
		assertEquals("Dear Pat\tLee café,\nSecond line\n", text(entry.getSuggestedFilter().filter(entry)));
	}

	@Test
	public void appleWorksGSCutInBodySaysSo() throws Exception {
		// 282 + 386 bytes of headers, the entry count, two 12 byte entries, the
		// 52 byte ruler, then the first bytes of the body's text block
		int cut = 282 + 386 + 2 + 2 * 12 + 52 + 10;
		ProdosFileEntry entry = store(0x8010, Arrays.copyOf(letter(), cut));
		assertEquals(AppleWorksGSWordProcessorFileFilter.PlainText.DAMAGED + "\n",
				text(entry.getSuggestedFilter().filter(entry)));
	}

	@Test
	public void appleWorksGSChunkWithoutParagraphs() throws Exception {
		byte[] gwp = new Awgs()
				.body(paragraph("Body"))
				.header()
				.footer(paragraph("Foot"))
				.build();
		ProdosFileEntry entry = store(0x8010, gwp);
		assertEquals("Body\n", text(entry.getSuggestedFilter().filter(entry)));
	}

	@Test
	public void teachDataForkIsText() throws Exception {
		byte[] teach = { 'H', 'e', 'l', 'l', 'o', 0x0d, 'W', 'o', 'r', 'l', 'd', (byte) 0x8e, 0x0d };
		ProdosFileEntry entry = store(0x5445, teach);
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(TeachFileFilter.class, filter);
		assertEquals("Hello\nWorldé\n", text(filter.filter(entry)));
	}

	@Test
	public void teachWithResourceForkDoesNotThrow() throws Exception {
		byte[] teach = { 'H', 'e', 'l', 'l', 'o', 0x0d };
		ProdosFileEntry entry = store(0x5445, teach);
		entry.setFileData(teach, new byte[] { 0, 0, 0, 0 });
		entry.setStorageType(0x05);		// GS/OS extended file
		String text = text(entry.getSuggestedFilter().filter(entry));
		assertTrue(text.startsWith("[The text could not be read: "), text);
	}

	@Test
	public void otherGsWordProcessorAuxTypesStayBinary() throws Exception {
		ProdosFileEntry entry = store(0x0000, new byte[] { 1, 2, 3 });
		assertInstanceOf(BinaryFileFilter.class, entry.getSuggestedFilter());
	}

	private static byte[] letter() {
		return new Awgs()
				.body(paragraph("Dear Pat", 0x09, "Lee ", 0x02, 0x01, "caf", 0x8e, 0x02, 0x00, ","),
					  paragraph("Second line"))
				.header(paragraph(""))
				.footer(paragraph("Page ", 0x05))
				.build();
	}

	private static String text(byte[] data) {
		return new String(data, StandardCharsets.UTF_8).replace("\r\n", "\n");
	}

	private static ProdosFileEntry store(int auxtype, byte[] data) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("gs.po", "GS",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "gs").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("LETTER");
		entry.setFiletype("GWP");
		entry.setAuxiliaryType(auxtype);
		entry.setFileData(data);
		return entry;
	}

	/** One paragraph: a 7 byte header (font Geneva, plain, 12 point, color 0), the text, then $0D. */
	static byte[] paragraph(Object... parts) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.writeBytes(new byte[] { 0x03, 0x00, 0x00, 0x0c, 0x00, 0x00, 0x00 });
		for (Object part : parts) {
			if (part instanceof String s) out.writeBytes(s.getBytes(StandardCharsets.US_ASCII));
			else out.write((Integer) part);
		}
		out.write(0x0d);
		return out.toByteArray();
	}

	/**
	 * Builds an AppleWorks GS word processor document: a 282 byte document
	 * header, 386 bytes of globals, then the body, header and footer chunks,
	 * each a SaveArray, its rulers and one text block.
	 */
	static class Awgs {
		private byte[][] body, header, footer;

		Awgs body(byte[]... paragraphs) { body = paragraphs; return this; }
		Awgs header(byte[]... paragraphs) { header = paragraphs; return this; }
		Awgs footer(byte[]... paragraphs) { footer = paragraphs; return this; }

		byte[] build() {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] docHeader = new byte[282];
			putShort(docHeader, 0, 0x1011);	// version
			putShort(docHeader, 2, 282);	// header size
			out.writeBytes(docHeader);
			byte[] globals = new byte[386];
			putShort(globals, 0, 0x0002);	// internal version
			putShort(globals, 52, 1);		// starting page number
			out.writeBytes(globals);
			chunk(out, body);
			chunk(out, header);
			chunk(out, footer);
			return out.toByteArray();
		}

		private static void chunk(ByteArrayOutputStream out, byte[][] paragraphs) {
			byte[] count = new byte[2];
			putShort(count, 0, paragraphs.length);
			out.writeBytes(count);
			if (paragraphs.length == 0) return;	// no entries, so no ruler and no text block
			int offset = 4;		// paragraphs follow the block's two length words
			for (byte[] paragraph : paragraphs) {
				byte[] entry = new byte[12];
				putShort(entry, 0, 0);			// text block
				putShort(entry, 2, offset);
				putShort(entry, 4, 0);			// attributes: not a page break
				putShort(entry, 6, 0);			// ruler
				putShort(entry, 8, 12);			// pixel height
				putShort(entry, 10, 1);			// lines
				out.writeBytes(entry);
				offset += paragraph.length;
			}
			byte[] ruler = new byte[52];
			putShort(ruler, 0, paragraphs.length);
			putShort(ruler, 2, 0x0011);		// left justified, single spaced
			putShort(ruler, 4, 0);
			putShort(ruler, 6, 0);
			putShort(ruler, 8, 480);
			out.writeBytes(ruler);
			int length = offset;
			byte[] block = new byte[4 + length];
			block[0] = (byte) length;
			block[1] = (byte) (length >> 8);
			putShort(block, 4, length);		// block size
			putShort(block, 6, length);		// block used
			int at = 8;
			for (byte[] paragraph : paragraphs) {
				System.arraycopy(paragraph, 0, block, at, paragraph.length);
				at += paragraph.length;
			}
			out.writeBytes(block);
		}

		private static void putShort(byte[] data, int offset, int value) {
			data[offset] = (byte) value;
			data[offset + 1] = (byte) (value >> 8);
		}
	}
}
