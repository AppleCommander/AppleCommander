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
import com.webcodepro.applecommander.storage.filters.imagehandlers.AppleImage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Shows an AppleWorks GS page layout document (ProDOS type $54, auxiliary type $8010).
 * <p>
 * As text (the default), page by page: each text frame's story, and a placeholder for each
 * page number, date and picture. Shapes, positions and type styles are not shown.
 * <p>
 * As a picture ({@link Output#PNG}), each page is drawn with its master page under it: text
 * frames with their stories laid out in them, page numbers and imported pictures (see
 * {@link AppleWorksGSPageLayoutPicture}). Text is drawn in the IIgs fonts the caller supplies
 * ({@link #setFonts}) when one matches, else in a stand-in font.
 * <p>
 * File layout (AppleWorks GS 1.1). All numbers are little-endian:
 * <ul>
 * <li>$02, word: $011A; $11A and the last word of the file: $770A. $38: sixteen color words
 *     ($0RGB). $138, word: nonzero when the left pages have a master page of their own.
 *     $13A, word: the number of pages. $152: the page rectangle (top, left, bottom, right).</li>
 * <li>From $1F2, one record for each master page (left, then right or only) and each page:
 *     an object count word and 6 more bytes, then the objects, newest first.</li>
 * <li>An object is a 56-byte record with its type word at +8 (1 text frame, 2 page number,
 *     3 date, 4 and 5 lines, 6 rectangle, 7 round rectangle, 8 oval, 9 picture) and its
 *     rectangle at +16. A picture is followed by a length dword and a QuickDraw II picture. A
 *     page number has its font family word at +26 and its style and size bytes at +28. A
 *     text frame has the rectangle its text is set in at +24 and its links at +38 (next) and
 *     +42 (previous, $FFFFFFFF for none), each the other frame's place in its page's object
 *     list and, in the high word, its page record; a frame that continues another stores
 *     nothing more, while the first frame of a story is followed by the whole story.</li>
 * <li>A story: a paragraph count word; for each paragraph 12 bytes (text block, offset in it,
 *     top, ruler, height, lines); the 52-byte rulers; then the text blocks, each a length
 *     dword and the bytes.</li>
 * <li>A ruler: at +2 a status word (alignment $10 left, $20 center, $40 right, $80 full;
 *     spacing 1 single, 2 one and a half, 4 double), at +6 the number of tab stops, at +8 the
 *     first-line indent, and from +12 the tab stops, each a place and a kind word (0 left,
 *     1 right, $FFFF decimal).</li>
 * <li>A paragraph: font family word, style, size and color bytes, a reserved word, then the
 *     text up to a carriage return. In the text, 1 and a word change the font; 2, 3 or 4 and a
 *     byte change the style, size or color.</li>
 * </ul>
 * Apple published no layout for this file type. The page records, objects and frame links
 * were worked out from documents AppleWorks GS 1.1 saved. A story's paragraph list, text
 * blocks, paragraph header and change codes are those of Apple II File Type Note $50/$8010.
 */
public class AppleWorksGSPageLayoutFileFilter implements FileFilter {
	private static final int PAGE_COUNT = 0x13A;
	private static final int FIRST_RECORD = 0x1F2;
	private static final int MARK = 0x770A;
	private static final int RECORD_SIZE = 56;
	private static final int RULER_SIZE = 52;
	static final long NO_LINK = 0xFFFFFFFFL;
	static final int TEXT = 1, PAGE_NUMBER = 2, DATE = 3, PICTURE = 9;

	private static final AppleImage referenceImage = AppleImage.create(1, 1);

	/** What the filter produces. */
	public enum Output { TEXT, PNG }

	private final Output output;
	private IigsFontLibrary fonts;

	public AppleWorksGSPageLayoutFileFilter() {
		this(Output.TEXT);
	}

	public AppleWorksGSPageLayoutFileFilter(Output output) {
		this.output = output;
	}

	/** The fonts a picture's text is drawn with when one matches; null (the default) for the stand-in font. */
	public void setFonts(IigsFontLibrary fonts) {
		this.fonts = fonts;
	}

	/** One page as read: its heading and what it shows, in file order. */
	record Page(String heading, boolean master, List<String> items) {}

	/** Text in one font family, style, size and color; the bytes are Macintosh characters and tabs. */
	record Run(byte[] text, int family, int style, int size, int color) {}

	/** A paragraph: its runs (at least one) and its 52-byte ruler. */
	record Paragraph(List<Run> runs, byte[] ruler) {}

	/**
	 * One object: its kind, rectangle and 56-byte record; for the first frame of a story the
	 * paragraphs, for a picture its bytes.
	 */
	record LayoutObject(int kind, int top, int left, int bottom, int right, byte[] record,
			List<Paragraph> story, byte[] picture) {
		int word(int offset) { return AppleWorksGSSpreadSheetFileFilter.word(record, offset); }
		int signed(int offset) { return (short) word(offset); }
		long next() { return AppleWorksGSSpreadSheetFileFilter.dword(record, 38); }
		long previous() { return AppleWorksGSSpreadSheetFileFilter.dword(record, 42); }
	}

	/** A master page or page record and its objects, in file order. */
	record PageRecord(String heading, boolean master, List<LayoutObject> objects) {}

	/** A document: the header (the bytes before the first page record) and the page records. */
	record Document(byte[] header, List<PageRecord> records) {
		int word(int offset) { return AppleWorksGSSpreadSheetFileFilter.word(header, offset); }
	}

	@Override
	public byte[] filter(FileEntry fileEntry) {
		Document document;
		try {
			document = readDocument(fileEntry.getFileData());
		} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
			// Not a layout this reader knows: show the bytes instead.
			return new BinaryFileFilter().filter(fileEntry);
		}
		if (output == Output.PNG) {
			return png(AppleWorksGSPageLayoutPicture.render(document, fonts));
		}
		StringBuilder text = new StringBuilder();
		for (Page page : pages(document)) {
			if (page.master() && page.items().isEmpty()) continue;
			text.append("--- ").append(page.heading()).append(" ---\n"); //$NON-NLS-1$ //$NON-NLS-2$
			for (String item : page.items()) {
				text.append(item).append("\n\n"); //$NON-NLS-1$
			}
		}
		return text.toString().getBytes(StandardCharsets.UTF_8);
	}

	@Override
	public String getSuggestedFileName(FileEntry fileEntry) {
		if (output == Output.PNG) {
			return fileEntry.getFilename() + "." + referenceImage.getFileExtension().toLowerCase();
		}
		return fileEntry.getFilename() + ".txt"; //$NON-NLS-1$
	}

	/** Saves the canvas as a picture, each line shown twice so the page keeps its proportions. */
	private static byte[] png(AppleWorksGSGraphicsFileFilter.Canvas canvas) {
		AppleImage image = AppleImage.create(canvas.width, canvas.height * 2);
		for (int y = 0; y < canvas.height; y++) {
			for (int x = 0; x < canvas.width; x++) {
				int rgb = canvas.rgb(x, y);
				image.setPoint(x, 2 * y, rgb);
				image.setPoint(x, 2 * y + 1, rgb);
			}
		}
		try {
			image.setFileExtension(referenceImage.getFileExtension());
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			image.save(out);
			return out.toByteArray();
		} catch (IOException e) {
			return null;
		}
	}

	/**
	 * Reads a page layout document: the two master pages, then each page, as text items.
	 * @throws IllegalArgumentException when the file does not have the expected layout
	 */
	static List<Page> read(byte[] data) {
		return pages(readDocument(data));
	}

	/** What each page shows as text. */
	private static List<Page> pages(Document document) {
		List<Page> pages = new ArrayList<>();
		for (PageRecord record : document.records()) {
			List<String> items = new ArrayList<>();
			for (LayoutObject o : record.objects()) {
				String item = text(o);
				if (item != null) items.add(item);
			}
			pages.add(new Page(record.heading(), record.master(), items));
		}
		return pages;
	}

	/** What an object shows as text, or null for a shape or a continued frame. */
	private static String text(LayoutObject o) {
		switch (o.kind()) {
		case PAGE_NUMBER:
			return "[page number]"; //$NON-NLS-1$
		case DATE:
			return "[date]"; //$NON-NLS-1$
		case PICTURE:
			return picture(o.picture());
		case TEXT: {
			if (o.story() == null) return null;	// continues another frame, whose story holds this text
			List<String> lines = new ArrayList<>();
			for (Paragraph paragraph : o.story()) {
				lines.add(text(paragraph));
			}
			return String.join("\n", lines); //$NON-NLS-1$
		}
		default:
			return null;
		}
	}

	/** The characters of one paragraph, without its font, style, size and color changes. */
	static String text(Paragraph paragraph) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		for (Run run : paragraph.runs()) bytes.writeBytes(run.text());
		byte[] all = bytes.toByteArray();
		return AppleWorksGSSpreadSheetFileFilter.text(all, 0, all.length);
	}

	/**
	 * Reads a page layout document: the two master pages, then each page.
	 * @throws IllegalArgumentException when the file does not have the expected layout
	 */
	static Document readDocument(byte[] data) {
		if (data.length < FIRST_RECORD + 26 || data[2] != 0x1A || data[3] != 0x01
				|| word(data, 0x11A) != MARK || word(data, data.length - 2) != MARK) {
			throw new IllegalArgumentException("Not an AppleWorks GS page layout document.");
		}
		int end = data.length - 2;
		int pageCount = word(data, PAGE_COUNT);
		List<PageRecord> records = new ArrayList<>();
		int[] position = { FIRST_RECORD };
		for (int i = 0; i < 2 + pageCount; i++) {
			int p = position[0];
			if (p + 8 > end) {
				throw new IllegalArgumentException("Page record " + i + " is missing.");
			}
			int count = word(data, p);
			position[0] = p + 8;
			List<LayoutObject> objects = new ArrayList<>();
			for (int k = 0; k < count; k++) {
				objects.add(readObject(data, position, end));
			}
			String heading = switch (i) {
				case 0 -> "Master page A"; //$NON-NLS-1$
				case 1 -> "Master page B"; //$NON-NLS-1$
				default -> "Page " + (i - 1); //$NON-NLS-1$
			};
			records.add(new PageRecord(heading, i < 2, objects));
		}
		if (position[0] != end) {
			throw new IllegalArgumentException("Bytes are left over before the closing mark.");
		}
		return new Document(Arrays.copyOf(data, FIRST_RECORD), records);
	}

	/** Reads one object and what follows it. */
	private static LayoutObject readObject(byte[] data, int[] position, int end) {
		int p = position[0];
		if (p + RECORD_SIZE > end) {
			throw new IllegalArgumentException("An object runs past the end of the file.");
		}
		int kind = word(data, p + 8);
		byte[] record = Arrays.copyOfRange(data, p, p + RECORD_SIZE);
		position[0] = p + RECORD_SIZE;
		List<Paragraph> story = null;
		byte[] picture = null;
		switch (kind) {
		case PAGE_NUMBER, DATE, 4, 5, 6, 7, 8:
			break;
		case PICTURE: {
			int q = position[0];
			if (q + 4 > end) {
				throw new IllegalArgumentException("A picture's length is missing.");
			}
			long length = dword(data, q);
			if (length > end - q - 4) {
				throw new IllegalArgumentException("A picture runs past the end of the file.");
			}
			position[0] = q + 4 + (int) length;
			picture = Arrays.copyOfRange(data, q + 4, q + 4 + (int) length);
			break;
		}
		case TEXT:
			if (dword(data, p + 42) == NO_LINK) {
				story = story(data, position, end);
			}
			break;
		default:
			throw new IllegalArgumentException("Unknown object type " + kind + ".");
		}
		return new LayoutObject(kind, (short) word(data, p + 16), (short) word(data, p + 18),
				(short) word(data, p + 20), (short) word(data, p + 22), record, story, picture);
	}

	/** An imported picture is one 640-mode pixel image; its size is shown when it is. */
	private static String picture(byte[] data) {
		int[] size = pixelImageSize(data);
		if (size != null) {
			return "[picture " + size[0] + " by " + size[1] + "]"; //$NON-NLS-1$ //$NON-NLS-2$ //$NON-NLS-3$
		}
		return "[picture]"; //$NON-NLS-1$
	}

	/**
	 * The width, height and row bytes of a picture that is one 640-mode pixel image (its rows of
	 * two bits a pixel start at 58), or null when it is something else.
	 */
	static int[] pixelImageSize(byte[] data) {
		int length = data.length;
		if (length >= 58 && data[10] == 0x11 && data[11] == (byte) 0x82
				&& data[12] == 0x01 && data[14] == 10 && data[24] == (byte) 0x90) {
			int rowBytes = word(data, 30);
			int top = (short) word(data, 32), left = (short) word(data, 34);
			int bottom = (short) word(data, 36), right = (short) word(data, 38);
			int height = bottom - top;
			if (rowBytes >= 1 && height >= 1 && 58 + rowBytes * height == length) {
				int width = Math.min(rowBytes * 4, right - left + (right == 639 ? 1 : 0));
				return new int[] { width, height, rowBytes };
			}
		}
		return null;
	}

	/** Reads a story: its paragraphs, each with its runs and ruler. */
	private static List<Paragraph> story(byte[] data, int[] position, int end) {
		int p = position[0];
		if (p + 2 > end) {
			throw new IllegalArgumentException("A story's paragraph count is missing.");
		}
		int paragraphs = word(data, p);
		p += 2;
		if (p + 12L * paragraphs > end) {
			throw new IllegalArgumentException("A story's paragraph list runs past the end of the file.");
		}
		int[] blockOf = new int[paragraphs], offsetOf = new int[paragraphs], rulerOf = new int[paragraphs];
		int rulers = 0, blockCount = 0;
		for (int i = 0; i < paragraphs; i++, p += 12) {
			blockOf[i] = word(data, p);
			offsetOf[i] = word(data, p + 2);
			rulerOf[i] = word(data, p + 6);
			rulers = Math.max(rulers, rulerOf[i] + 1);
			blockCount = Math.max(blockCount, blockOf[i] + 1);
		}
		int rulerStart = p;
		p += RULER_SIZE * rulers;
		int[] blockStart = new int[blockCount], blockLength = new int[blockCount];
		for (int i = 0; i < blockCount; i++) {
			if (p + 4 > end) {
				throw new IllegalArgumentException("A text block's length is missing.");
			}
			long length = dword(data, p);
			if (length < 4 || length > end - p - 4) {
				throw new IllegalArgumentException("A text block runs past the end of the file.");
			}
			blockStart[i] = p + 4;
			blockLength[i] = (int) length;
			p += 4 + (int) length;
		}
		position[0] = p;
		List<Paragraph> list = new ArrayList<>();
		for (int i = 0; i < paragraphs; i++) {
			int r = rulerStart + RULER_SIZE * rulerOf[i];
			byte[] ruler = Arrays.copyOfRange(data, r, r + RULER_SIZE);
			list.add(paragraph(data, blockStart[blockOf[i]], blockLength[blockOf[i]], offsetOf[i], ruler));
		}
		return list;
	}

	/** One paragraph: its characters split into runs at each font, style, size and color change. */
	private static Paragraph paragraph(byte[] data, int blockStart, int blockLength, int offset, byte[] ruler) {
		if (offset + 7 > blockLength) {
			throw new IllegalArgumentException("A paragraph starts outside its text block.");
		}
		int family = word(data, blockStart + offset), style = data[blockStart + offset + 2] & 0xff;
		int size = data[blockStart + offset + 3] & 0xff, color = data[blockStart + offset + 4] & 0xff;
		List<Run> runs = new ArrayList<>();
		ByteArrayOutputStream text = new ByteArrayOutputStream();
		for (int i = offset + 7; i < blockLength && data[blockStart + i] != 13; i++) {
			int b = data[blockStart + i] & 0xff;
			if (b == 1 && i + 2 < blockLength) {
				close(runs, text, family, style, size, color);
				family = word(data, blockStart + i + 1);
				i += 2;
			} else if (b >= 2 && b <= 4 && i + 1 < blockLength) {
				close(runs, text, family, style, size, color);
				int value = data[blockStart + i + 1] & 0xff;
				if (b == 2) style = value;
				else if (b == 3) size = value;
				else color = value;
				i += 1;
			} else if (b == 9 || b >= 32) {
				text.write(b);
			}
		}
		close(runs, text, family, style, size, color);
		if (runs.isEmpty()) runs.add(new Run(new byte[0], family, style, size, color));
		return new Paragraph(runs, ruler);
	}

	private static void close(List<Run> runs, ByteArrayOutputStream text, int family, int style, int size, int color) {
		if (text.size() > 0) {
			runs.add(new Run(text.toByteArray(), family, style, size, color));
			text.reset();
		}
	}

	private static int word(byte[] data, int offset) {
		return AppleWorksGSSpreadSheetFileFilter.word(data, offset);
	}

	private static long dword(byte[] data, int offset) {
		return AppleWorksGSSpreadSheetFileFilter.dword(data, offset);
	}
}
