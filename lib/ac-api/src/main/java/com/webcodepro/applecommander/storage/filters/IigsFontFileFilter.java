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

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Shows an Apple IIgs QuickDraw II bitmap font (ProDOS type $C8, auxiliary type $0000) as a PNG
 * specimen or as a text summary.
 * <p>
 * File layout. Every number is little-endian:
 * <ul>
 * <li>The family name as a Pascal string (a length byte, then the characters).</li>
 * <li>The QuickDraw II font header: offset to the font record in words (6 or more), family
 *     number, style, point size, version, fbrExtent. Longer headers keep extra words after these.</li>
 * <li>The Macintosh-style font record, starting that many words after the header: fontType,
 *     firstChar, lastChar, widMax, kernMax, nDescent, fRectWidth, fRectHeight, owTLoc, ascent,
 *     descent, leading, rowWords; then the font strike (fRectHeight rows of rowWords words, the
 *     leftmost pixel in the high bit), the location table (lastChar - firstChar + 3 words: the
 *     strike column each glyph starts at, then the missing-symbol glyph and an end mark) and,
 *     owTLoc words after the owTLoc field, the offset/width table (same count: high byte the
 *     glyph's offset from the pen less kernMax, low byte the advance; $FFFF marks a missing
 *     character).</li>
 * </ul>
 * The layout follows Apple II File Type Note $C8/$0000 (Apple IIgs Font File), the Apple IIgs
 * Toolbox Reference, volume 2 (QuickDraw II font definition), and the font record in Inside
 * Macintosh, volume I.
 * <p>
 * The specimen has a caption in a Java font (family, size, style, number), every character from
 * firstChar to lastChar drawn from the font's own strike in a grid of 16 a row, and, when the font
 * has every letter it needs, a sample sentence. Glyphs are drawn at {@value #SCALE} times their
 * size. A file that does not read as a font is shown as its bytes.
 */
public class IigsFontFileFilter implements FileFilter {
	public enum Output { PNG, TEXT }

	public static final int SCALE = 2;
	public static final int COLUMNS = 16;
	public static final String SAMPLE = "The quick brown fox jumps over the lazy dog.";
	/** Larger files are shown as bytes; QuickDraw II fonts fit in 64 KB. */
	public static final int MAXIMUM_SIZE = 1024 * 1024;
	static final int MARGIN = 8;
	static final int CAPTION_HEIGHT = 24;
	static final int GAP = 8;
	static final int MISSING = 0xffff;

	private final Output output;

	public IigsFontFileFilter() {
		this(Output.PNG);
	}

	public IigsFontFileFilter(Output output) {
		this.output = output;
	}

	/** One font, as read from the file. */
	public record IigsFont(String name, int headerWords, int family, int style, int size, int version, int fbrExtent,
			int fontType, int firstChar, int lastChar, int widMax, int kernMax, int nDescent, int fRectWidth,
			int fRectHeight, int ascent, int descent, int leading, int rowWords, byte[] strike,
			int[] locations, int[] offsetWidths) {

		/** True when the character has a glyph of its own. */
		public boolean has(int code) {
			return code >= firstChar && code <= lastChar && offsetWidths[code - firstChar] != MISSING;
		}

		/** Index into the tables: the character's own, or the missing-symbol glyph's. */
		int index(int code) {
			return has(code) ? code - firstChar : lastChar - firstChar + 1;
		}

		public int advance(int code) {
			return offsetWidths[index(code)] & 0xff;
		}

		/** Where the glyph image starts, relative to the pen. */
		public int origin(int code) {
			return kernMax + (offsetWidths[index(code)] >> 8);
		}

		public int imageWidth(int code) {
			int i = index(code);
			return locations[i + 1] - locations[i];
		}

		/** True when the glyph's pixel at column x, row y of its image is set. */
		public boolean pixel(int code, int x, int y) {
			int column = locations[index(code)] + x;
			if (column >= rowWords * 16) {
				return false;	// past the strike's edge, which a real font's last entry can be
			}
			return (strike[y * rowWords * 2 + column / 8] >> (7 - column % 8) & 1) != 0;
		}

		public int lineHeight() {
			return ascent + descent + leading;
		}
	}

	/** Where the specimen puts things, in image pixels. */
	record Layout(int width, int height, int gridX, int gridY, int cellWidth, int cellHeight, int penInset,
			int rows, int sampleY, boolean sample) {
		/** The pen position (left) and top of the glyph rows for the n-th character of the grid. */
		int penX(int n) {
			return gridX + (n % COLUMNS) * cellWidth * SCALE + penInset * SCALE;
		}
		int top(int n) {
			return gridY + (n / COLUMNS) * cellHeight * SCALE + SCALE;
		}
	}

	@Override
	public byte[] filter(FileEntry fileEntry) {
		IigsFont font = readOrNull(fileEntry.getFileData());
		if (font == null) {
			return new BinaryFileFilter().filter(fileEntry);
		}
		if (output == Output.TEXT) {
			return summary(font).getBytes(StandardCharsets.UTF_8);
		}
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			ImageIO.write(specimen(font), "png", out);
			return out.toByteArray();
		} catch (IOException e) {
			return new BinaryFileFilter().filter(fileEntry);
		}
	}

	@Override
	public String getSuggestedFileName(FileEntry fileEntry) {
		if (readOrNull(fileEntry.getFileData()) == null) {
			return new BinaryFileFilter().getSuggestedFileName(fileEntry);
		}
		return fileEntry.getFilename() + (output == Output.TEXT ? ".txt" : ".png");
	}

	/** True when the bytes read as a QuickDraw II font file. */
	public static boolean isFont(byte[] data) {
		return readOrNull(data) != null;
	}

	static IigsFont readOrNull(byte[] data) {
		try {
			return read(data);
		} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
			return null;
		}
	}

	/**
	 * Reads a font file: the family name, then the font.
	 * @throws IllegalArgumentException when the bytes are not a font this class reads
	 */
	public static IigsFont read(byte[] data) {
		if (data == null || data.length < 2 || data.length > MAXIMUM_SIZE || 1 + (data[0] & 0xff) + 12 > data.length) {
			throw new IllegalArgumentException("Not a QuickDraw II font file.");
		}
		int nameLength = data[0] & 0xff;
		String name = new String(data, 1, nameLength, StandardCharsets.ISO_8859_1);
		int h = 1 + nameLength;
		int headerWords = word(data, h);
		if (headerWords < 6) {
			throw new IllegalArgumentException("The font header is too short.");
		}
		int m = h + 2 * headerWords;
		if (m + 26 > data.length) {
			throw new IllegalArgumentException("The font record runs past the end of the file.");
		}
		int first = word(data, m + 2), last = word(data, m + 4);
		int rectHeight = word(data, m + 14), owTLoc = word(data, m + 16), rowWords = word(data, m + 24);
		if (first > last || last > 255 || rectHeight < 1 || rectHeight > 255 || rowWords < 1 || rowWords > 4096) {
			throw new IllegalArgumentException("The font record is out of range.");
		}
		int strikeAt = m + 26;
		int strikeBytes = rowWords * 2 * rectHeight;
		int count = last - first + 3;
		int locationsAt = strikeAt + strikeBytes;
		int widthsAt = m + 16 + 2 * owTLoc;
		if (locationsAt + 2 * count > data.length || widthsAt + 2 * (count - 1) > data.length) {
			throw new IllegalArgumentException("The font tables run past the end of the file.");
		}
		int[] locations = new int[count];
		int[] widths = new int[count];
		for (int i = 0; i < count; i++) {
			locations[i] = word(data, locationsAt + 2 * i);
			// The offset/width table's last entry is an end mark ($FFFF) that some fonts leave out.
			widths[i] = i < count - 1 || widthsAt + 2 * i + 2 <= data.length ? word(data, widthsAt + 2 * i) : MISSING;
		}
		for (int i = 0; i + 1 < count; i++) {
			// The last entry may run a few pixels past the strike (Times 14 in System 6 does);
			// those pixels are drawn blank
			if (locations[i] > locations[i + 1]) {
				throw new IllegalArgumentException("The location table is out of order.");
			}
		}
		for (int i = 0; i < count - 1; i++) {
			if (widths[i] != MISSING && locations[i + 1] - locations[i] > 255) {
				throw new IllegalArgumentException("A glyph is wider than a font allows.");
			}
		}
		int kernMax = (short) word(data, m + 8);
		if (kernMax < -255 || kernMax > 255) {
			throw new IllegalArgumentException("The font's kern is out of range.");
		}
		byte[] strike = java.util.Arrays.copyOfRange(data, strikeAt, strikeAt + strikeBytes);
		return new IigsFont(name, headerWords, word(data, h + 2), word(data, h + 4), word(data, h + 6),
				word(data, h + 8), word(data, h + 10), word(data, m), first, last, word(data, m + 6),
				kernMax, (short) word(data, m + 10), word(data, m + 12), rectHeight,
				word(data, m + 18), word(data, m + 20), word(data, m + 22), rowWords, strike, locations, widths);
	}

	/** A text description of the font. */
	public static String summary(IigsFont font) {
		int present = 0;
		for (int c = font.firstChar(); c <= font.lastChar(); c++) {
			if (font.has(c)) present++;
		}
		StringBuilder sb = new StringBuilder();
		sb.append(String.format("Family name: %s%n", font.name()));
		sb.append(String.format("Family number: $%04X (%d)%n", font.family(), font.family()));
		sb.append(String.format("Size: %d point%n", font.size()));
		sb.append(String.format("Style: %s%n", styleName(font.style())));
		sb.append(String.format("Version: $%04X%n", font.version()));
		sb.append(String.format("Characters: $%02X to $%02X (%d with glyphs)%n", font.firstChar(), font.lastChar(), present));
		sb.append(String.format("Ascent: %d%nDescent: %d%nLeading: %d%n", font.ascent(), font.descent(), font.leading()));
		sb.append(String.format("Widest advance (widMax): %d%n", font.widMax()));
		sb.append(String.format("Kern (kernMax): %d%n", font.kernMax()));
		sb.append(String.format("Font rectangle: %d by %d%n", font.fRectWidth(), font.fRectHeight()));
		sb.append(String.format("Strike: %d bytes a row%n", font.rowWords() * 2));
		sb.append(String.format("Font type: $%04X%nfbrExtent: %d%n", font.fontType(), font.fbrExtent()));
		return sb.toString();
	}

	static String styleName(int style) {
		String[] names = { "bold", "italic", "underline", "outline", "shadow" };
		List<String> parts = new ArrayList<>();
		for (int i = 0; i < names.length; i++) {
			if ((style & (1 << i)) != 0) parts.add(names[i]);
		}
		return parts.isEmpty() ? "plain" : String.join(", ", parts);
	}

	static String caption(IigsFont font) {
		String name = font.name().isEmpty() ? "(no name)" : font.name();
		String style = font.style() == 0 ? "" : " " + styleName(font.style());
		return String.format("%s %d%s (family $%04X)", name, font.size(), style, font.family());
	}

	private static boolean canSetSample(IigsFont font) {
		for (char c : SAMPLE.toCharArray()) {
			if (!font.has(c)) return false;
		}
		return true;
	}

	static Layout layout(IigsFont font, int captionWidth) {
		int penInset = 1 + Math.max(0, -font.kernMax());
		int right = Math.min(font.widMax(), 255);
		for (int c = font.firstChar(); c <= font.lastChar(); c++) {
			if (!font.has(c)) continue;
			right = Math.max(right, Math.max(font.advance(c), font.origin(c) + font.imageWidth(c)));
		}
		int cellWidth = penInset + right + 1;
		int cellHeight = font.fRectHeight() + 2;
		int characters = font.lastChar() - font.firstChar() + 1;
		int rows = (characters + COLUMNS - 1) / COLUMNS;
		int gridX = MARGIN;
		int gridY = MARGIN + CAPTION_HEIGHT;
		int gridWidth = Math.min(characters, COLUMNS) * cellWidth * SCALE;
		int sampleY = gridY + rows * cellHeight * SCALE + GAP;
		boolean sample = canSetSample(font);
		int sampleWidth = 0;
		if (sample) {
			for (char c : SAMPLE.toCharArray()) sampleWidth += font.advance(c);
			sampleWidth = (sampleWidth + penInset + 1) * SCALE;
		}
		int width = 2 * MARGIN + Math.max(captionWidth, Math.max(gridWidth, sampleWidth));
		int height = sampleY + (sample ? (font.fRectHeight() + 2) * SCALE + GAP : 0) + MARGIN - GAP;
		return new Layout(width, height, gridX, gridY, cellWidth, cellHeight, penInset, rows, sampleY, sample);
	}

	/** Draws the specimen picture. */
	public static BufferedImage specimen(IigsFont font) {
		Font captionFont = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
		String caption = caption(font);
		BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
		Graphics2D pg = probe.createGraphics();
		FontMetrics metrics = pg.getFontMetrics(captionFont);
		int captionWidth = metrics.stringWidth(caption);
		pg.dispose();

		Layout layout = layout(font, captionWidth);
		BufferedImage image = new BufferedImage(layout.width(), layout.height(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, layout.width(), layout.height());
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(Color.BLACK);
		g.setFont(captionFont);
		g.drawString(caption, MARGIN, MARGIN + metrics.getAscent());

		// Cell borders in light gray, so blank characters still show their place.
		g.setColor(new Color(0xdd, 0xdd, 0xdd));
		int characters = font.lastChar() - font.firstChar() + 1;
		for (int n = 0; n < characters; n++) {
			int x = layout.gridX() + (n % COLUMNS) * layout.cellWidth() * SCALE;
			int y = layout.gridY() + (n / COLUMNS) * layout.cellHeight() * SCALE;
			g.drawRect(x, y, layout.cellWidth() * SCALE - 1, layout.cellHeight() * SCALE - 1);
		}
		g.dispose();

		for (int n = 0; n < characters; n++) {
			int code = font.firstChar() + n;
			if (font.has(code)) {
				drawGlyph(image, font, code, layout.penX(n), layout.top(n));
			}
		}
		if (layout.sample()) {
			int pen = layout.gridX() + layout.penInset() * SCALE;
			int top = layout.sampleY() + SCALE;
			for (char c : SAMPLE.toCharArray()) {
				drawGlyph(image, font, c, pen, top);
				pen += font.advance(c) * SCALE;
			}
		}
		return image;
	}

	private static void drawGlyph(BufferedImage image, IigsFont font, int code, int penX, int top) {
		int left = penX + font.origin(code) * SCALE;
		for (int y = 0; y < font.fRectHeight(); y++) {
			for (int x = 0; x < font.imageWidth(code); x++) {
				if (!font.pixel(code, x, y)) continue;
				for (int dy = 0; dy < SCALE; dy++) {
					for (int dx = 0; dx < SCALE; dx++) {
						int px = left + x * SCALE + dx, py = top + y * SCALE + dy;
						if (px >= 0 && py >= 0 && px < image.getWidth() && py < image.getHeight()) {
							image.setRGB(px, py, 0x000000);
						}
					}
				}
			}
		}
	}

	private static int word(byte[] data, int offset) {
		return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8;
	}
}
