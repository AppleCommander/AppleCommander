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

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercise the AppleWorks word processor filter with small synthetic
 * documents built here, following File Type Note $1A: a 300 byte header,
 * then two byte line records ending with $FF $FF.
 */
public class AppleWorksWordProcessorFileFilterTest {
	private static final int TAB = 0x16;
	private static final int TAB_FILL = 0x17;
	private static final int STICKY_SPACE = 0x0b;

	@Test
	public void textKeepsTabsAndStickySpaces() throws Exception {
		byte[] awp = new Awp(true)
				.text(true, "Name", TAB, TAB_FILL, TAB_FILL, "Bird")
				.text(true, "New", STICKY_SPACE, "York")
				.end();
		assertEquals("Name\tBird\nNew York\n", render(awp, Mode.TEXT));
	}

	@Test
	public void htmlEscapesMarkupCharacters() throws Exception {
		byte[] awp = new Awp(false)
				.text(true, "if a<b & b>c")
				.end();
		String html = render(awp, Mode.HTML);
		assertTrue(html.contains("if a&lt;b &amp; b&gt;c<br>"), html);
	}

	@Test
	public void htmlSpacesStayInsideTheirRecord() throws Exception {
		// The first record ends with two spaces; the next record's length
		// byte is $20 (a space), which must not be read as text.
		String thirty = "abcdefghijklmnopqrstuvwxyz0123";
		byte[] awp = new Awp(false)
				.text(false, "End  ")
				.text(true, thirty)
				.end();
		String html = render(awp, Mode.HTML);
		assertTrue(html.contains("End&nbsp;&nbsp;" + thirty + "<br>"), html);
	}

	@Test
	public void htmlShowsTabs() throws Exception {
		byte[] awp = new Awp(true)
				.text(true, "A", TAB, "B")
				.end();
		String html = render(awp, Mode.HTML);
		assertTrue(html.contains("A<span style=\"white-space: pre\">\t</span>B<br>"), html);
	}

	@Test
	public void rtfEscapesControlCharactersAndKeepsTabs() throws Exception {
		byte[] awp = new Awp(true)
				.text(true, "C:\\{x}", TAB, "y")
				.end();
		String rtf = render(awp, Mode.RTF);
		assertTrue(rtf.contains("C:\\\\\\{x\\}\\tab y\\par"), rtf);
	}

	@Test
	public void plainDocumentIsUnchanged() throws Exception {
		byte[] awp = new Awp(false)
				.text(true, "Hello")
				.cr()
				.text(true, "World")
				.end();
		assertEquals("Hello\n\nWorld\n", render(awp, Mode.TEXT));
	}

	@Test
	public void stickySpaceInHtmlAndRtf() throws Exception {
		byte[] awp = new Awp(true)
				.text(true, "New", STICKY_SPACE, "York")
				.end();
		assertTrue(render(awp, Mode.HTML).contains("New&nbsp;York<br>"));
		assertTrue(render(awp, Mode.RTF).contains("New\\~York\\par"));
	}

	@Test
	public void rtfDropsTabFill() throws Exception {
		byte[] awp = new Awp(true)
				.text(true, "A", TAB, TAB_FILL, TAB_FILL, "B")
				.end();
		assertTrue(render(awp, Mode.RTF).contains("A\\tab B\\par"));
	}

	@Test
	public void rtfUnderlineOffEndsItsControlWord() throws Exception {
		byte[] awp = new Awp(true)
				.text(true, 0x07, "x", 0x08, "y")	// underline on, x, underline off, y
				.end();
		String rtf = render(awp, Mode.RTF);
		assertTrue(rtf.contains("\\ul x\\ulnone y\\par"), rtf);
	}

	@Test
	public void rulerRecordIsNotText() throws Exception {
		// A tab ruler record has $FF in its screen column byte.
		byte[] awp = new Awp(true)
				.raw(0x05, 0x00, 0xff, 0x03, '=', '<', '=')
				.text(true, "A")
				.end();
		assertEquals("A\n", render(awp, Mode.TEXT));
	}

	@Test
	public void versionWordIsSkipped() throws Exception {
		// Version byte +183 is 0, but a $00 $1E version word still comes first.
		byte[] awp = new Awp(false)
				.raw(0x00, 0x1e)
				.text(true, "Hello")
				.end();
		assertEquals("Hello\n", render(awp, Mode.TEXT));
	}

	private enum Mode { TEXT, HTML, RTF }

	private static String render(byte[] data, Mode mode) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("awp.po", "AWP",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "awp").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("LETTER");
		entry.setFiletype("AWP");
		entry.setFileData(data);
		AppleWorksWordProcessorFileFilter filter = new AppleWorksWordProcessorFileFilter();
		switch (mode) {
			case HTML -> filter.selectHtmlRendering();
			case RTF -> filter.selectRtfRendering();
			default -> filter.selectTextRendering();
		}
		String text = new String(filter.filter(entry), StandardCharsets.ISO_8859_1);
		return text.replace("\r\n", "\n");
	}

	/** Builds an AppleWorks word processor file in memory. */
	static class Awp {
		private final ByteArrayOutputStream out = new ByteArrayOutputStream();

		/** @param version3 writes SFMinVers 30 and the invalid first line record AppleWorks 3.0 expects. */
		Awp(boolean version3) {
			byte[] header = new byte[300];
			header[4] = 0x4f;
			for (int i=0; i<80; i+=8) header[5+i] = '|';	// tab stops (not read by the filter)
			header[85] = 'L';
			header[183] = (byte)(version3 ? 30 : 0);
			out.writeBytes(header);
			if (version3) out.writeBytes(new byte[] { 0, 0 });
		}
		/** A text record; parts are strings or single control bytes. */
		Awp text(boolean endsParagraph, Object... parts) {
			ByteArrayOutputStream text = new ByteArrayOutputStream();
			for (Object part : parts) {
				if (part instanceof String s) text.writeBytes(s.getBytes(StandardCharsets.US_ASCII));
				else text.write((Integer) part);
			}
			byte[] bytes = text.toByteArray();
			out.write(bytes.length + 2);
			out.write(0x00);
			out.write(0x00);	// screen column
			out.write(bytes.length | (endsParagraph ? 0x80 : 0x00));
			out.writeBytes(bytes);
			return this;
		}
		/** Bytes written as they are. */
		Awp raw(int... bytes) {
			for (int b : bytes) out.write(b);
			return this;
		}
		/** A carriage return line record (a blank line). */
		Awp cr() {
			out.write(0x00);
			out.write(0xd0);
			return this;
		}
		byte[] end() {
			out.write(0xff);
			out.write(0xff);
			return out.toByteArray();
		}
	}
}
