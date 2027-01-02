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
import org.applecommander.converter.WordPerfectConverter;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * WordPerfect for the Apple II ($A0) used to fall through to a hex dump in acx export
 * and the SWT viewer; it now goes through the JavaFX view's own converter. There is no
 * real WordPerfect document here, so the documents are built from the codes the
 * converter reads, and the filter is checked against the converter's own text.
 */
public class WordPerfectFileFilterTest {
	private static byte[] bytes(Object... parts) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (Object part : parts) {
			if (part instanceof String s) out.writeBytes(s.getBytes(StandardCharsets.US_ASCII));
			else out.write((Integer) part);
		}
		return out.toByteArray();
	}

	/**
	 * Body text with a tab, bold and underline codes, a centered line, a header, and the
	 * codes real WordPerfect documents use most: soft returns and soft page breaks where a
	 * line wrapped, soft hyphens, a hard hyphen and a footnote.
	 */
	private static final byte[] LETTER = bytes(
			"Dear", 0x09, "Pat Lee,", 0x0a,
			0x9d, "Bold", 0x9c, " and ", 0x94, "underlined", 0x95, 0x0a,
			0xc3, 0, 0, 0, 0, "Centered", 0x83,
			0xd1, 0, 0, 0xff, 0xff, 0, 0, "Header text", 0xff, 0, 0,
			"Last", 0xa0, "line", 0x0a,
			"A wrapped", 0x0d, "line, a tra", 0xad, "ditional ever", 0xac, "green, page", 0x0b, "wrap,", 0x0a,
			"June 10", 0xa9, "17", 0xd2, 1, 3, 0xff, 0x0a, 0x4a, "Note", 0x0d, "text", 0xd2, ".", 0x0a,
			"a)", 0xcc, 0x0a, 0x0f, 0xcc, "Indented", 0x0c, "Next page");

	private static ProdosFileEntry store(byte[] data) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("wp.po", "WP",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "wp").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("LETTER");
		entry.setFiletype(0xa0);
		entry.setFileData(data);
		return entry;
	}

	private static String converterText(byte[] data) {
		AppleWorksGSWordProcessorFileFilter.PlainText text = new AppleWorksGSWordProcessorFileFilter.PlainText();
		new WordPerfectConverter(DataBuffer.wrap(data)).convert(text);
		StringWriter out = new StringWriter();
		PrintWriter writer = new PrintWriter(out);
		text.print(writer);
		writer.flush();
		return out.toString().replace(System.lineSeparator(), "\n");
	}

	private static String text(byte[] data) {
		return new String(data, StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n");
	}

	@Test
	public void wordPerfectIsRoutedToItsTextFilter() throws Exception {
		ProdosFileEntry entry = store(LETTER);
		FileFilter filter = entry.getSuggestedFilter();
		assertInstanceOf(WordPerfectFileFilter.class, filter);
		assertEquals("LETTER.txt", filter.getSuggestedFileName(entry));
	}

	@Test
	public void bodyTextMatchesTheConverter() throws Exception {
		ProdosFileEntry entry = store(LETTER);
		String exported = text(entry.getSuggestedFilter().filter(entry));
		assertEquals(converterText(LETTER), exported);
		assertTrue(exported.startsWith("Dear\tPat Lee,\nBold and underlined\nCentered\nLast line\n"), exported);
		assertFalse(exported.contains("Header text"), "headers are not body text: " + exported);
		assertTrue(exported.contains("A wrapped line, a traditional evergreen, page wrap,\n"), exported);
		assertTrue(exported.contains("June 10-17[Note text].\n"), exported);
		assertTrue(exported.contains("a)\tIndented\nNext page"), exported);
	}

	/** The header text was sliced with its end position as its length, so the converter threw. */
	@Test
	public void headerAfterTheStartDoesNotStopTheConverter() {
		assertDoesNotThrow(() -> converterText(LETTER));
	}

	/** A centered or aligned line is one line: no blank line before or after it. */
	@Test
	public void alignedLinesAddNoBlankLines() {
		assertEquals("Title\n", converterText(bytes(0xc3, 0, 0, 0, 0, "Title", 0x83, 0x0a)));
		assertEquals("Before\nTitle\nAfter\n",
				converterText(bytes("Before", 0x0a, 0xc3, 0, 0, 0, 0, "Title", 0x83, 0x0a, "After", 0x0a)));
		assertEquals("Before\nTitle\n",
				converterText(bytes("Before", 0xc3, 0, 0, 0, 0, "Title", 0x83)));
		assertEquals("Right\nNext",
				converterText(bytes(0xc4, 0x0a, 0, 0, 0, "Right", 0x84, 0x0a, "Next")));
		assertEquals("One\nTwo\nThree\n",
				converterText(bytes("One", 0x0a, 0x81, "Two", 0x0a, 0x82, "Three", 0x0a)));
	}

	/** A header ends with its code repeated; that byte is not the start of another header. */
	@Test
	public void headerClosingCodeIsSkipped() {
		assertEquals("Body\n",
				converterText(bytes(0xd1, 0, 0, 0xff, 0xff, 0, 0, "Head", 0xff, 0, 0, 0xd1, "Body", 0x0a)));
		// A header and a footer, each closed, then the body.
		assertEquals("Body\n", converterText(bytes(
				0xd1, 0, 0, 0xff, 0xff, 0, 0, "Head", 0xff, 0, 0, 0xd1,
				0xd1, 2, 0, 0xff, 0xff, 0, 0, "Foot", 0xff, 0, 2, 0xd1, "Body", 0x0a)));
		// Without closing codes, the second header is still read as a header.
		assertEquals("Body\n", converterText(bytes(
				0xd1, 0, 0, 0xff, 0xff, 0, 0, "Head", 0xff, 0, 0,
				0xd1, 2, 0, 0xff, 0xff, 0, 0, "Foot", 0xff, 0, 2, "Body", 0x0a)));
	}

	/** A pitch of zero no longer divides by zero and loses the rest of the document. */
	@Test
	public void pitchZeroKeepsTheText() {
		assertEquals("Text\n", converterText(bytes(0xcb, 0, 0, 0, 0, 0xcb, "Text", 0x0a)));
	}

	@Test
	public void truncatedCommandKeepsTheTextBeforeIt() throws Exception {
		byte[] damaged = bytes("Kept text", 0x0a, 0xf7, 1, 2, 3);
		ProdosFileEntry entry = store(damaged);
		assertEquals("Kept text\n", text(entry.getSuggestedFilter().filter(entry)));
	}
}
