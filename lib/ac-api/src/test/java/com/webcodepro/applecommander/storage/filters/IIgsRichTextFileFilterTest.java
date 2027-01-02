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
import org.applecommander.converter.AppleWorksGSRichTextReader;
import org.applecommander.converter.RichText;
import org.applecommander.converter.TeachRichTextReader;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AppleWorks GS ($50/$8010) and Teach ($50/$5445) documents exported as RTF.
 * Every document is built here, byte by byte.
 */
public class IIgsRichTextFileFilterTest {
	// ---------------------------------------------------------------- AppleWorks GS

	@Test
	public void appleWorksGSFormattingInRtf() throws Exception {
		byte[] gwp = sampleAwgs(true);
		ProdosFileEntry entry = store("LETTER", 0x8010, gwp, null);
		AppleWorksGSRtfFileFilter filter = new AppleWorksGSRtfFileFilter();
		String rtf = new String(filter.filter(entry), StandardCharsets.US_ASCII);
		assertEquals("LETTER.rtf", filter.getSuggestedFileName(entry));

		assertTrue(rtf.startsWith("{\\rtf1\\ansi"), rtf);
		assertTrue(rtf.trim().endsWith("}"));
		// Font table: Geneva first, then Times.
		assertTrue(rtf.contains("{\\fonttbl{\\f0\\fnil Geneva;}{\\f1\\fnil Times;}}"), rtf);
		// Color table: black (palette entry 0) and red (palette entry 5 = $0D00).
		assertTrue(rtf.contains("{\\colortbl;\\red0\\green0\\blue0;\\red221\\green0\\blue0;}"), rtf);
		// Page: US Letter, ruler zero half an inch in.
		assertTrue(rtf.contains("\\paperw12240\\paperh15840\\margl720\\margr720"), rtf);
		// First paragraph: left 40, indent 80, right 560 (80 per inch), tabs right and decimal.
		assertTrue(rtf.contains("\\pard\\plain\\ql\\li720\\fi720\\ri720\\tqr\\tx3600\\tqdec\\tx5400 "), rtf);
		assertTrue(rtf.contains("{\\f0\\fs24\\cf1 Dear }{\\f0\\fs24\\cf1\\b Pat}{\\f0\\fs24\\cf1 \\tab Lee caf\\u233?,}"), rtf);
		// Second paragraph: centered, double spaced, after a page break; Times 18 red italic outline shadow.
		assertTrue(rtf.contains("\\page\n\\pard\\plain\\qc\\li720\\ri720\\sl480\\slmult1 "), rtf);
		assertTrue(rtf.contains("{\\f1\\fs36\\cf2\\i\\outl\\shad Big}{\\f1\\fs36\\cf2\\ul\\super 2}"), rtf);
		// Running header and footer with fields.
		assertTrue(rtf.contains("{\\header \\pard\\plain\\ql\\li720\\ri720 {\\f0\\fs24\\cf1 Report}\\par\n}"), rtf);
		assertTrue(rtf.contains("{\\footer \\pard\\plain\\qr\\li720\\ri720 {\\f0\\fs24\\cf1 Page }"
				+ "{\\f0\\fs24\\cf1 {\\field{\\*\\fldinst PAGE}{\\fldrslt [Page#]}}}"
				+ "{\\f0\\fs24\\cf1  on }{\\f0\\fs24\\cf1 {\\field{\\*\\fldinst DATE}{\\fldrslt [Date]}}}\\par\n}"), rtf);
		assertFalse(rtf.contains("\\doccomm"), "an undamaged file has no notes");
		assertBalanced(rtf);
	}

	@Test
	public void appleWorksGSRtfTextMatchesTextExport() throws Exception {
		byte[] gwp = sampleAwgs(false);
		ProdosFileEntry entry = store("LETTER", 0x8010, gwp, null);
		String text = new String(new AppleWorksGSWordProcessorFileFilter().filter(entry), StandardCharsets.UTF_8)
				.replace("\r\n", "\n");
		assertEquals("Dear Pat\tLee café,\nBig2\n", text);
		assertEquals(text, AppleWorksGSRichTextReader.read(gwp).bodyText());
	}

	@Test
	public void appleWorksGSDamagedFileKeepsWhatIsReadable() {
		byte[] gwp = sampleAwgs(true);
		// Cut the file in the middle of the footer's text block: the body and header stay.
		byte[] cut = Arrays.copyOf(gwp, gwp.length - 10);
		RichText doc = AppleWorksGSRichTextReader.read(cut);
		assertEquals("Dear Pat\tLee café,\nBig2\n", doc.bodyText());
		assertEquals(1, doc.header().size());
		assertTrue(doc.footer().isEmpty());
		assertFalse(doc.notes().isEmpty());
		String rtf = org.applecommander.converter.RtfWriter.write(doc);
		assertTrue(rtf.contains("\\doccomm"), rtf);

		// Too short to be a document at all.
		RichText empty = AppleWorksGSRichTextReader.read(new byte[10]);
		assertTrue(empty.body().isEmpty());
		assertFalse(empty.notes().isEmpty());

		// Garbage after the globals.
		byte[] garbage = Arrays.copyOf(gwp, gwp.length);
		Arrays.fill(garbage, 282 + 386, garbage.length, (byte) 0xff);
		assertDoesNotThrow(() -> org.applecommander.converter.RtfWriter.write(AppleWorksGSRichTextReader.read(garbage)));
	}

	@Test
	public void appleWorksGSKeepTogetherBitKeepsSpacing() {
		// Status $1A: left justified, one and a half spacing, keep the paragraph on one page.
		Awgs awgs = new Awgs();
		awgs.body(new byte[][] { ruler(0x001a, 40, 40, 560, new int[0][]) }, para(0, "Kept"));
		awgs.header(new byte[][] { ruler(0x0011, 40, 40, 560, new int[0][]) }, para(0, ""));
		awgs.footer(new byte[][] { ruler(0x0011, 40, 40, 560, new int[0][]) }, para(0, ""));
		String rtf = org.applecommander.converter.RtfWriter.write(AppleWorksGSRichTextReader.read(awgs.build()));
		assertTrue(rtf.contains("\\sl360\\slmult1 "), rtf);
	}

	@Test
	public void appleWorksGSPageBreakEntryCountsItsTextBlock() {
		// Body entries {block 0, offset 4, attributes 0} and {block 1, offset 4, attributes 1},
		// followed by both text blocks; the header and footer come after the second block.
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		byte[] docHeader = new byte[282];
		putShort(docHeader, 2, 282);
		out.writeBytes(docHeader);
		out.writeBytes(new byte[386]);
		byte[] body = (byte[]) para(0, "Body")[1];
		byte[] entries = new byte[2 + 24];
		putShort(entries, 0, 2);
		putShort(entries, 2 + 2, 4);
		putShort(entries, 2 + 8, 12);
		putShort(entries, 2 + 10, 1);
		putShort(entries, 14 + 0, 1);		// text block 1
		putShort(entries, 14 + 2, 4);
		putShort(entries, 14 + 4, 1);		// page break
		out.writeBytes(entries);
		out.writeBytes(ruler(0x0011, 40, 40, 560, new int[0][]));
		textBlock(out, body);
		textBlock(out, new byte[0]);
		Awgs rest = new Awgs();
		rest.header(new byte[][] { ruler(0x0011, 40, 40, 560, new int[0][]) }, para(0, "Head"));
		rest.footer(new byte[][] { ruler(0x0011, 40, 40, 560, new int[0][]) }, para(0, "Foot"));
		rest.writeChunks(out);
		RichText doc = AppleWorksGSRichTextReader.read(out.toByteArray());
		assertEquals("Body\n", doc.bodyText());
		assertEquals(1, doc.header().size());
		assertEquals("Head", doc.header().getFirst().runs().getFirst().text());
		assertEquals(1, doc.footer().size());
		assertTrue(doc.notes().isEmpty(), doc.notes().toString());
	}

	/** A text block: its long length, the block size and used words, then the paragraphs. */
	private static void textBlock(java.io.ByteArrayOutputStream out, byte[] paragraphs) {
		byte[] block = new byte[8];
		putShort(block, 0, 4 + paragraphs.length);
		putShort(block, 4, 4 + paragraphs.length);
		putShort(block, 6, 4 + paragraphs.length);
		out.writeBytes(block);
		out.writeBytes(paragraphs);
	}

	/**
	 * Body: two paragraphs with different rulers and a page break between
	 * them; header "Report"; footer "Page #N on <date>", right aligned.
	 */
	static byte[] sampleAwgs(boolean pageBreak) {
		Awgs awgs = new Awgs();
		awgs.palette[5] = 0x0d00;
		byte[] ruler0 = ruler(0x0011, 40, 80, 560, new int[][] { { 200, 0x0001 }, { 300, 0xffff } });
		byte[] ruler1 = ruler(0x0024, 40, 40, 560, new int[0][]);
		awgs.body(new byte[][] { ruler0, ruler1 },
				para(0, "Dear ", 0x02, 0x01, "Pat", 0x02, 0x00, 0x09, "Lee caf", 0x8e, ","),
				pageBreak ? null : new Object[0],
				para(1, 0x01, 20, 0x00, 0x03, 18, 0x04, 5, 0x02, 0x1a, "Big", 0x02, 0x44, "2"));
		awgs.header(new byte[][] { ruler(0x0011, 40, 40, 560, new int[0][]) }, para(0, "Report"));
		awgs.footer(new byte[][] { ruler(0x0041, 40, 40, 560, new int[0][]) },
				para(0, "Page ", 0x05, " on ", 0x06));
		return awgs.build();
	}

	/** A paragraph using the given ruler: Geneva 12, plain, color 0, then the parts and $0D. */
	static Object[] para(int ruler, Object... parts) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.writeBytes(new byte[] { 0x03, 0x00, 0x00, 0x0c, 0x00, 0x00, 0x00 });
		for (Object part : parts) {
			if (part instanceof String s) out.writeBytes(s.getBytes(StandardCharsets.US_ASCII));
			else out.write((Integer) part);
		}
		out.write(0x0d);
		return new Object[] { ruler, out.toByteArray() };
	}

	static byte[] ruler(int status, int left, int indent, int right, int[][] tabs) {
		byte[] r = new byte[52];
		putShort(r, 0, 1);
		putShort(r, 2, status);
		putShort(r, 4, left);
		putShort(r, 6, indent);
		putShort(r, 8, right);
		putShort(r, 10, tabs.length);
		for (int i = 0; i < tabs.length; i++) {
			putShort(r, 12 + 4 * i, tabs[i][0]);
			putShort(r, 14 + 4 * i, tabs[i][1]);
		}
		return r;
	}

	/**
	 * Builds an AppleWorks GS word processor document: a 282 byte header with
	 * the color table at 56, 386 bytes of globals, then the body, header and
	 * footer chunks, each with its paragraph entries, rulers and one text block.
	 * A null paragraph is a page-break entry.
	 */
	static class Awgs {
		final int[] palette = new int[16];
		private byte[][] bodyRulers, headerRulers, footerRulers;
		private Object[][] body, header, footer;

		void body(byte[][] rulers, Object[]... paragraphs) { bodyRulers = rulers; body = paragraphs; }
		void header(byte[][] rulers, Object[]... paragraphs) { headerRulers = rulers; header = paragraphs; }
		void footer(byte[][] rulers, Object[]... paragraphs) { footerRulers = rulers; footer = paragraphs; }

		byte[] build() {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] docHeader = new byte[282];
			putShort(docHeader, 0, 0x1011);
			putShort(docHeader, 2, 282);
			for (int i = 0; i < 16; i++) putShort(docHeader, 56 + 2 * i, palette[i]);
			out.writeBytes(docHeader);
			byte[] globals = new byte[386];
			putShort(globals, 0, 0x0002);
			putShort(globals, 52, 1);
			out.writeBytes(globals);
			chunk(out, bodyRulers, body);
			writeChunks(out);
			return out.toByteArray();
		}

		/** Write the header and footer chunks. */
		void writeChunks(ByteArrayOutputStream out) {
			chunk(out, headerRulers, header);
			chunk(out, footerRulers, footer);
		}

		private static void chunk(ByteArrayOutputStream out, byte[][] rulers, Object[][] paragraphs) {
			byte[] count = new byte[2];
			putShort(count, 0, (int) Arrays.stream(paragraphs).filter(p -> p == null || p.length > 0).count());
			out.writeBytes(count);
			int offset = 4;
			ByteArrayOutputStream text = new ByteArrayOutputStream();
			for (Object[] paragraph : paragraphs) {
				if (paragraph != null && paragraph.length == 0) continue;
				byte[] entry = new byte[12];
				if (paragraph == null) {
					putShort(entry, 4, 1);          // page break
				} else {
					byte[] bytes = (byte[]) paragraph[1];
					putShort(entry, 2, offset);
					putShort(entry, 6, (Integer) paragraph[0]);
					putShort(entry, 8, 12);
					putShort(entry, 10, 1);
					offset += bytes.length;
					text.writeBytes(bytes);
				}
				out.writeBytes(entry);
			}
			for (byte[] ruler : rulers) out.writeBytes(ruler);
			byte[] block = new byte[8];
			putShort(block, 0, offset);
			putShort(block, 4, offset);
			putShort(block, 6, offset);
			out.writeBytes(block);
			out.writeBytes(text.toByteArray());
		}
	}

	// ---------------------------------------------------------------- Teach

	@Test
	public void teachStylesFromResourceFork() throws Exception {
		byte[] text = "Hello bold\rCaf\u008e\tnext\r".getBytes(StandardCharsets.ISO_8859_1);
		byte[] styleBlock = teachStyleBlock(
				teachRuler(10, 30, 545, 1, new int[] { 64, 128 }),
				new int[][] {
						{ 0xfffe, 0x00, 8, 0x0000 },        // Shaston 8 black
						{ 0x0014, 0x15, 12, 0x5555 },       // Times 12 bold underline shadow, red
						{ 0x0016, 0x0a, 10, 0x1111 },       // Courier 10 italic outline, blue
				},
				new int[][] { { 6, 0 }, { 4, 1 }, { 11, 2 } });
		ProdosFileEntry entry = store("NOTES", 0x5445, text, resourceFork(styleBlock));
		TeachRtfFileFilter filter = new TeachRtfFileFilter();
		String rtf = new String(filter.filter(entry), StandardCharsets.US_ASCII);
		assertEquals("NOTES.rtf", filter.getSuggestedFileName(entry));

		assertTrue(rtf.contains("{\\fonttbl{\\f0\\fnil Shaston;}{\\f1\\fnil Times;}{\\f2\\fnil Courier;}}"), rtf);
		assertTrue(rtf.contains("{\\colortbl;\\red0\\green0\\blue0;\\red221\\green0\\blue0;\\red0\\green0\\blue255;}"), rtf);
		// Centered, left margin 10, first line 30, right margin 545 (80 per inch), tabs at 64 and 128.
		assertTrue(rtf.contains("\\pard\\plain\\qc\\li180\\fi360\\ri990\\tx1152\\tx2304 "
				+ "{\\f0\\fs16\\cf1 Hello }{\\f1\\fs24\\cf2\\b\\ul\\shad bold}\\par\n"), rtf);
		assertTrue(rtf.contains("{\\f2\\fs20\\cf3\\i\\outl Caf\\u233?\\tab next}\\par\n"), rtf);
		assertFalse(rtf.contains("\\doccomm"), rtf);
		assertBalanced(rtf);

		assertEquals("Hello bold\nCafé\tnext\n", TeachRichTextReader.read(text, resourceFork(styleBlock)).bodyText());
	}

	@Test
	public void teachWithoutResourceForkIsShaston8() throws Exception {
		byte[] text = "Plain\r".getBytes(StandardCharsets.US_ASCII);
		ProdosFileEntry entry = store("PLAIN", 0x5445, text, null);
		String rtf = new String(new TeachRtfFileFilter().filter(entry), StandardCharsets.US_ASCII);
		assertTrue(rtf.contains("{\\f0\\fs16 Plain}\\par"), rtf);
		assertTrue(rtf.contains("no resource fork"), rtf);
	}

	@Test
	public void teachDamagedResourceForkDoesNotThrow() {
		byte[] text = "Words\r".getBytes(StandardCharsets.US_ASCII);
		byte[] fork = resourceFork(teachStyleBlock(teachRuler(0, 0, 545, 0, new int[0]),
				new int[][] { { 0x0003, 0x01, 12, 0 } }, new int[][] { { 6, 0 } }));
		// Point the map past the end of the fork.
		byte[] damaged = Arrays.copyOf(fork, fork.length);
		putShort(damaged, 4, 0x7fff);
		RichText doc = TeachRichTextReader.read(text, damaged);
		assertEquals("Words\n", doc.bodyText());
		assertFalse(doc.notes().isEmpty());
		// Runs that cover less text than there is: the last style goes on.
		RichText shortRuns = TeachRichTextReader.read("Words and more\r".getBytes(StandardCharsets.US_ASCII), fork);
		assertEquals("Words and more\n", shortRuns.bodyText());
		assertTrue(shortRuns.body().getFirst().runs().stream().allMatch(r -> r.has(RichText.BOLD)));
		assertFalse(shortRuns.notes().isEmpty());
	}

	/** A TERuler: margins, justification, then tab type 2 with the given stops (or type 1, interval 64, if none). */
	static byte[] teachRuler(int leftMargin, int leftIndent, int rightMargin, int just, int[] tabs) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		writeShort(out, leftMargin);
		writeShort(out, leftIndent);
		writeShort(out, rightMargin);
		writeShort(out, just);
		writeShort(out, 0);         // extra line spacing
		writeShort(out, 0);         // flags
		writeInt(out, 0);           // user data
		if (tabs.length == 0) {
			writeShort(out, 1);
			writeShort(out, 64);
		} else {
			writeShort(out, 2);
			for (int tab : tabs) {
				writeShort(out, 0);
				writeShort(out, tab);
			}
			writeShort(out, 0xffff);
			writeShort(out, 0xffff);
		}
		return out.toByteArray();
	}

	/** A TEFormat: version, ruler list, style list ({family, face, size, fore color}), style runs ({length, style}). */
	static byte[] teachStyleBlock(byte[] ruler, int[][] styles, int[][] runs) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		writeShort(out, 0);
		writeInt(out, ruler.length);
		out.writeBytes(ruler);
		writeInt(out, styles.length * 12);
		for (int[] style : styles) {
			writeShort(out, style[0]);
			out.write(style[1]);
			out.write(style[2]);
			writeShort(out, style[3]);
			writeShort(out, 0xffff);
			writeInt(out, 0);
		}
		writeInt(out, runs.length);
		for (int[] run : runs) {
			writeInt(out, run[0]);
			writeInt(out, run[1] * 12);
		}
		return out.toByteArray();
	}

	/**
	 * A resource fork with one resource, rStyleBlock ($8012) ID 1: the 140 byte
	 * header, the map (32 fixed bytes, no free blocks, a two-slot index), then the data.
	 */
	static byte[] resourceFork(byte[] styleBlock) {
		int mapOffset = 140;
		int toIndex = 32;
		int mapSize = toIndex + 2 * 20;
		byte[] fork = new byte[mapOffset + mapSize + styleBlock.length];
		putInt(fork, 4, mapOffset);
		putInt(fork, 8, mapSize);
		int m = mapOffset;
		putInt(fork, m + 6, mapOffset);
		putInt(fork, m + 10, mapSize);
		putShort(fork, m + 14, toIndex);
		putInt(fork, m + 20, 2);        // index slots
		putInt(fork, m + 24, 1);        // used
		int r = m + toIndex;
		putShort(fork, r, 0x8012);
		putInt(fork, r + 2, 1);
		putInt(fork, r + 6, mapOffset + mapSize);
		putShort(fork, r + 10, 0);
		putInt(fork, r + 12, styleBlock.length);
		System.arraycopy(styleBlock, 0, fork, mapOffset + mapSize, styleBlock.length);
		return fork;
	}

	// ---------------------------------------------------------------- helpers

	/** Every group closes, none closes early, and the text is 7-bit. */
	private static void assertBalanced(String rtf) {
		int depth = 0;
		for (int i = 0; i < rtf.length(); i++) {
			char ch = rtf.charAt(i);
			assertTrue(ch < 0x80, "7-bit output");
			if (ch == '\\') i++;
			else if (ch == '{') depth++;
			else if (ch == '}') {
				depth--;
				assertTrue(depth > 0 || i == rtf.trim().length() - 1, "group closed early at " + i);
			}
		}
		assertEquals(0, depth);
	}

	private static ProdosFileEntry store(String name, int auxtype, byte[] data, byte[] resourceFork) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("gs.po", "GS",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "gs").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename(name);
		entry.setFiletype("GWP");
		entry.setAuxiliaryType(auxtype);
		if (resourceFork == null) entry.setFileData(data);
		else entry.setFileData(data, resourceFork);
		return entry;
	}

	private static void writeShort(ByteArrayOutputStream out, int value) {
		out.write(value);
		out.write(value >> 8);
	}

	private static void writeInt(ByteArrayOutputStream out, int value) {
		writeShort(out, value);
		writeShort(out, value >> 16);
	}

	private static void putShort(byte[] data, int offset, int value) {
		data[offset] = (byte) value;
		data[offset + 1] = (byte) (value >> 8);
	}

	private static void putInt(byte[] data, int offset, int value) {
		putShort(data, offset, value);
		putShort(data, offset + 2, value >> 16);
	}
}
