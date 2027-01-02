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

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Shows the text of an AppleWorks GS page layout document (ProDOS type $54, auxiliary type
 * $8010), page by page: each text frame's story, and a placeholder for each page number, date
 * and picture. Shapes, positions and type styles are not shown.
 * <p>
 * File layout (AppleWorks GS 1.1). All numbers are little-endian:
 * <ul>
 * <li>$02, word: $011A; $11A and the last word of the file: $770A. $13A, word: the number of
 *     pages.</li>
 * <li>From $1F2, one record for each master page (left, then right or only) and each page:
 *     an object count word and 6 more bytes, then the objects, newest first.</li>
 * <li>An object is a 56-byte record with its type word at +8 (1 text frame, 2 page number,
 *     3 date, 4 and 5 lines, 6 rectangle, 7 round rectangle, 8 oval, 9 picture) and its
 *     rectangle at +16. A picture is followed by a length dword and a QuickDraw II picture. A
 *     text frame has its links at +38 (next) and +42 (previous, $FFFFFFFF for none); a frame
 *     that continues another stores nothing more, while the first frame of a story is followed
 *     by the whole story.</li>
 * <li>A story: a paragraph count word; for each paragraph 12 bytes (text block, offset in it,
 *     top, ruler, height, lines); the 52-byte rulers; then the text blocks, each a length
 *     dword and the bytes.</li>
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
	private static final long NO_LINK = 0xFFFFFFFFL;
	private static final int TEXT = 1, PAGE_NUMBER = 2, DATE = 3, PICTURE = 9;

	/** One page as read: its heading and what it shows, in file order. */
	record Page(String heading, boolean master, List<String> items) {}

	@Override
	public byte[] filter(FileEntry fileEntry) {
		List<Page> pages;
		try {
			pages = read(fileEntry.getFileData());
		} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
			// Not a layout this reader knows: show the bytes instead.
			return new BinaryFileFilter().filter(fileEntry);
		}
		StringBuilder text = new StringBuilder();
		for (Page page : pages) {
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
		return fileEntry.getFilename() + ".txt"; //$NON-NLS-1$
	}

	/**
	 * Reads a page layout document: the two master pages, then each page.
	 * @throws IllegalArgumentException when the file does not have the expected layout
	 */
	static List<Page> read(byte[] data) {
		if (data.length < FIRST_RECORD + 26 || data[2] != 0x1A || data[3] != 0x01
				|| word(data, 0x11A) != MARK || word(data, data.length - 2) != MARK) {
			throw new IllegalArgumentException("Not an AppleWorks GS page layout document.");
		}
		int end = data.length - 2;
		int pageCount = word(data, PAGE_COUNT);
		List<Page> pages = new ArrayList<>();
		int[] position = { FIRST_RECORD };
		for (int i = 0; i < 2 + pageCount; i++) {
			int p = position[0];
			if (p + 8 > end) {
				throw new IllegalArgumentException("Page record " + i + " is missing.");
			}
			int count = word(data, p);
			position[0] = p + 8;
			List<String> items = new ArrayList<>();
			for (int k = 0; k < count; k++) {
				String item = readObject(data, position, end);
				if (item != null) items.add(item);
			}
			String heading = switch (i) {
				case 0 -> "Master page A"; //$NON-NLS-1$
				case 1 -> "Master page B"; //$NON-NLS-1$
				default -> "Page " + (i - 1); //$NON-NLS-1$
			};
			pages.add(new Page(heading, i < 2, items));
		}
		if (position[0] != end) {
			throw new IllegalArgumentException("Bytes are left over before the closing mark.");
		}
		return pages;
	}

	/** Reads one object and returns what it shows as text, or null for a shape or a continued frame. */
	private static String readObject(byte[] data, int[] position, int end) {
		int p = position[0];
		if (p + RECORD_SIZE > end) {
			throw new IllegalArgumentException("An object runs past the end of the file.");
		}
		int kind = word(data, p + 8);
		position[0] = p + RECORD_SIZE;
		switch (kind) {
		case PAGE_NUMBER:
			return "[page number]"; //$NON-NLS-1$
		case DATE:
			return "[date]"; //$NON-NLS-1$
		case 4, 5, 6, 7, 8:
			return null;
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
			return picture(data, q + 4, (int) length);
		}
		case TEXT:
			if (dword(data, p + 42) != NO_LINK) {
				return null;	// continues another frame, whose story holds this text
			}
			return story(data, position, end);
		default:
			throw new IllegalArgumentException("Unknown object type " + kind + ".");
		}
	}

	/** An imported picture is one 640-mode pixel image; its size is shown when it is. */
	private static String picture(byte[] data, int start, int length) {
		if (length >= 58 && data[start + 10] == 0x11 && data[start + 11] == (byte) 0x82
				&& data[start + 12] == 0x01 && data[start + 14] == 10 && data[start + 24] == (byte) 0x90) {
			int rowBytes = word(data, start + 30);
			int top = (short) word(data, start + 32), left = (short) word(data, start + 34);
			int bottom = (short) word(data, start + 36), right = (short) word(data, start + 38);
			int height = bottom - top;
			if (rowBytes >= 1 && height >= 1 && 58 + rowBytes * height == length) {
				int width = Math.min(rowBytes * 4, right - left + (right == 639 ? 1 : 0));
				return "[picture " + width + " by " + height + "]"; //$NON-NLS-1$ //$NON-NLS-2$ //$NON-NLS-3$
			}
		}
		return "[picture]"; //$NON-NLS-1$
	}

	/** Reads a story and returns its paragraphs, one a line. */
	private static String story(byte[] data, int[] position, int end) {
		int p = position[0];
		if (p + 2 > end) {
			throw new IllegalArgumentException("A story's paragraph count is missing.");
		}
		int paragraphs = word(data, p);
		p += 2;
		if (p + 12L * paragraphs > end) {
			throw new IllegalArgumentException("A story's paragraph list runs past the end of the file.");
		}
		int[] blockOf = new int[paragraphs], offsetOf = new int[paragraphs];
		int rulers = 0, blockCount = 0;
		for (int i = 0; i < paragraphs; i++, p += 12) {
			blockOf[i] = word(data, p);
			offsetOf[i] = word(data, p + 2);
			rulers = Math.max(rulers, word(data, p + 6) + 1);
			blockCount = Math.max(blockCount, blockOf[i] + 1);
		}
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
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < paragraphs; i++) {
			lines.add(paragraph(data, blockStart[blockOf[i]], blockLength[blockOf[i]], offsetOf[i]));
		}
		return String.join("\n", lines); //$NON-NLS-1$
	}

	/** The characters of one paragraph, without its font, style, size and color changes. */
	private static String paragraph(byte[] data, int blockStart, int blockLength, int offset) {
		if (offset + 7 > blockLength) {
			throw new IllegalArgumentException("A paragraph starts outside its text block.");
		}
		ByteArrayOutputStream text = new ByteArrayOutputStream();
		for (int i = offset + 7; i < blockLength && data[blockStart + i] != 13; i++) {
			int b = data[blockStart + i] & 0xff;
			if (b == 1 && i + 2 < blockLength) {
				i += 2;
			} else if (b >= 2 && b <= 4 && i + 1 < blockLength) {
				i += 1;
			} else if (b == 9 || b >= 32) {
				text.write(b);
			}
		}
		byte[] bytes = text.toByteArray();
		return AppleWorksGSSpreadSheetFileFilter.text(bytes, 0, bytes.length);
	}

	private static int word(byte[] data, int offset) {
		return AppleWorksGSSpreadSheetFileFilter.word(data, offset);
	}

	private static long dword(byte[] data, int offset) {
		return AppleWorksGSSpreadSheetFileFilter.dword(data, offset);
	}
}
