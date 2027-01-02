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

import com.webcodepro.applecommander.storage.filters.AppleWorksGSGraphicsFileFilter.Canvas;
import com.webcodepro.applecommander.storage.filters.AppleWorksGSPageLayoutFileFilter.Document;
import com.webcodepro.applecommander.storage.filters.AppleWorksGSPageLayoutFileFilter.LayoutObject;
import com.webcodepro.applecommander.storage.filters.AppleWorksGSPageLayoutFileFilter.PageRecord;
import com.webcodepro.applecommander.storage.filters.AppleWorksGSPageLayoutFileFilter.Paragraph;
import com.webcodepro.applecommander.storage.filters.AppleWorksGSPageLayoutFileFilter.Run;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static com.webcodepro.applecommander.storage.filters.AppleWorksGSPageLayoutFileFilter.*;

/**
 * Draws the pages of an AppleWorks GS page layout document on 640-mode pixels, top to bottom,
 * two black lines apart. Each page is drawn over its master page (master page A under the
 * left, even-numbered, pages when the document has left and right master pages; master page B
 * otherwise), each page's objects back to front:
 * <ul>
 * <li>Text frames: the story is set in the frame's text rectangle and flows on through the
 *     frames linked to it. The file records how many lines each paragraph took but not where
 *     they break, so the lines are broken here by the rule that reproduced the line counts
 *     AppleWorks GS 1.1 saved in test documents: as many whole words as fit (spaces after the
 *     last word stay on the line; a word wider than the line is cut), the first line starting
 *     at the ruler's indent.
 *     A tab moves to the next tab stop to its right (a right stop ends the text after it at
 *     the stop, a decimal stop puts its first period there), or is as wide as a space when
 *     there is none. A line is as high as the highest font on it (ascent + descent + leading,
 *     with at least one unit of leading); double spacing adds the line height less the
 *     descent, one and a half spacing half of that, rounded up, below the line. Set Spacing
 *     (spacing bits 0 and status bit 14 set, the status word's high byte holding $40 plus the
 *     height less one) makes every line that high, but never less than a font's ascent plus
 *     descent. A line goes to the next linked frame unless it is at
 *     least one pixel shorter than the room left; text past the last frame is not drawn.
 *     Lines are aligned left, centered, right or (full, except a paragraph's last line)
 *     widened at their spaces, as the ruler says. Letters are drawn in black and clipped to
 *     the frame.</li>
 * <li>Page numbers: the page's number, in the object's font, from its rectangle's top left
 *     corner, clipped to it.</li>
 * <li>Pictures that are a 640-mode pixel image: the pixels, unscaled, from the rectangle's top
 *     left corner and clipped to it, in the document's colors.</li>
 * </ul>
 * Dates (the date the page is printed), lines, rectangles, ovals and other pictures are not
 * drawn.
 * <p>
 * Text is drawn from a QuickDraw II font in the library when it has the family at exactly that
 * size, with the style bits the font does not hold itself drawn as QuickDraw II is understood
 * to draw them (as {@link AppleWorksGSGraphicsFileFilter} does). Otherwise a stand-in, Java's sans-serif, is
 * drawn at one and a half times the point size and at twice the height, every two of its rows
 * becoming one line; its line is the point size plus one high and the same style bits are drawn
 * on it.
 */
final class AppleWorksGSPageLayoutPicture {
	static final int DEFAULT_WIDTH = 680, DEFAULT_HEIGHT = 396;	// letter paper, 80 across and 36 down an inch
	static final int GAP = 2;
	private static final int MAXIMUM_WIDTH = 4096;
	private static final int MAXIMUM_HEIGHT = 8192;	// canvas lines; later pages are left out
	private static final int MAXIMUM_CHAIN = 1024;
	private static final int BLACK = 1;

	private final Document document;
	private final IigsFontLibrary fonts;
	private final Map<String, Face> faces = new HashMap<>();
	/** For each text frame, the lines set in it. */
	private final Map<LayoutObject, List<Line>> frameLines = new IdentityHashMap<>();

	private AppleWorksGSPageLayoutPicture(Document document, IigsFontLibrary fonts) {
		this.document = document;
		this.fonts = fonts;
	}

	/** Draws the document's pages; text uses a font from the library when one matches. */
	static Canvas render(Document document, IigsFontLibrary fonts) {
		return new AppleWorksGSPageLayoutPicture(document, fonts).render();
	}

	private Canvas render() {
		List<PageRecord> records = document.records();
		int width = DEFAULT_WIDTH, height = DEFAULT_HEIGHT;
		int pageTop = (short) document.word(0x152), pageLeft = (short) document.word(0x154);
		int pageBottom = (short) document.word(0x156), pageRight = (short) document.word(0x158);
		if (pageRight > pageLeft && pageBottom > pageTop && pageRight > 0 && pageBottom > 0) {
			width = pageRight;
			height = pageBottom;
		}
		for (PageRecord record : records) {
			for (LayoutObject o : record.objects()) {
				width = Math.max(width, o.right());
				height = Math.max(height, o.bottom());
			}
		}
		width = Math.min(width, MAXIMUM_WIDTH);
		height = Math.min(height, MAXIMUM_HEIGHT);
		int pages = Math.max(1, records.size() - 2);
		pages = Math.max(1, Math.min(pages, (MAXIMUM_HEIGHT + GAP) / (height + GAP)));
		int[] colors = new int[16];
		for (int i = 0; i < 16; i++) colors[i] = document.word(0x38 + 2 * i);
		Canvas canvas = new Canvas(width, pages * height + (pages - 1) * GAP, colors);

		for (PageRecord record : records) {
			for (LayoutObject o : record.objects()) {
				if (o.kind() == TEXT && o.story() != null) flow(chain(o));
			}
		}
		boolean leftAndRight = document.word(0x138) != 0;
		for (int page = 1; page <= pages; page++) {
			int top = (page - 1) * (height + GAP);
			if (page > 1) {
				for (int y = top - GAP; y < top; y++) {
					for (int x = 0; x < width; x++) canvas.plot(x, y, BLACK);
				}
			}
			Page target = new Page(canvas, top, height, page);
			if (records.size() > 1) draw(target, records.get(leftAndRight && page % 2 == 0 ? 0 : 1));
			if (records.size() > page + 1) draw(target, records.get(page + 1));
		}
		return canvas;
	}

	/** Where a page goes on the canvas, and its number. */
	private record Page(Canvas canvas, int top, int height, int number) {
		void plot(int x, int y, int color) {
			if (y >= 0 && y < height) canvas.plot(x, top + y, color);
		}
	}

	/** Draws a record's objects back to front (the first in the file is in front). */
	private void draw(Page page, PageRecord record) {
		List<LayoutObject> objects = record.objects();
		for (int i = objects.size() - 1; i >= 0; i--) {
			LayoutObject o = objects.get(i);
			switch (o.kind()) {
			case TEXT -> frame(page, o);
			case PAGE_NUMBER -> pageNumber(page, o);
			case PICTURE -> picture(page, o);
			default -> { }
			}
		}
	}

	// ---- text flow

	/** A frame and the frames its text continues in, following the next links. */
	private List<LayoutObject> chain(LayoutObject first) {
		List<LayoutObject> chain = new ArrayList<>();
		chain.add(first);
		LayoutObject o = first;
		while (chain.size() < MAXIMUM_CHAIN) {
			LayoutObject next = resolve(o.next());
			if (next == null || next.story() != null || chain.contains(next)) break;
			chain.add(next);
			o = next;
		}
		return chain;
	}

	/** The text frame a link names, or null. */
	private LayoutObject resolve(long link) {
		if (link == NO_LINK) return null;
		int index = (int) (link & 0xffff), record = (int) (link >>> 16);
		if (record >= document.records().size()) return null;
		List<LayoutObject> objects = document.records().get(record).objects();
		if (index >= objects.size() || objects.get(index).kind() != TEXT) return null;
		return objects.get(index);
	}

	/** The rectangle a frame's text is set in: as stored, or the frame inset by 1 down and 4 across. */
	private static int[] textRect(LayoutObject o) {
		int top = o.signed(24), left = o.signed(26), bottom = o.signed(28), right = o.signed(30);
		if (bottom > top && right > left) return new int[] { top, left, bottom, right };
		return new int[] { o.top() + 1, o.left() + 4, o.bottom() - 1, o.right() - 4 };
	}

	/** One line set in a frame: its characters, where it starts and how it is placed. */
	private record Line(Shaped paragraph, int start, int end, int y, int ascent, boolean last) {}

	/** Sets the story of the chain's first frame in the chain's frames. */
	private void flow(List<LayoutObject> chain) {
		for (LayoutObject o : chain) frameLines.put(o, new ArrayList<>());
		int frame = 0, y = 0;
		for (Paragraph paragraph : chain.get(0).story()) {
			Shaped s = shape(paragraph);
			int at = 0;
			do {
				int[] rect = textRect(chain.get(frame));
				int[] line = breakLine(s, at, rect[3] - rect[1]);
				while (y + line[1] >= rect[2] - rect[0]) {
					if (frame + 1 >= chain.size()) return;	// the rest does not fit
					frame++;
					y = 0;
					rect = textRect(chain.get(frame));
					line = breakLine(s, at, rect[3] - rect[1]);
				}
				frameLines.get(chain.get(frame)).add(new Line(s, at, line[0], y, line[2], line[0] >= s.codes.length));
				y += line[1];
				at = line[0];
			} while (at < s.codes.length);
		}
	}

	/** A paragraph's characters with, for each, its face and width, and the ruler's settings. */
	private static final class Shaped {
		byte[] codes;
		Face[] faces;
		int[] widths;
		Face first;
		int alignment, spacing, indent;
		int customHeight;	// the Set Spacing line height; 0 when none is set
		int[][] tabs;	// place, kind; left to right
	}

	private Shaped shape(Paragraph paragraph) {
		Shaped s = new Shaped();
		int n = 0;
		for (Run run : paragraph.runs()) n += run.text().length;
		s.codes = new byte[n];
		s.faces = new Face[n];
		s.widths = new int[n];
		int i = 0;
		for (Run run : paragraph.runs()) {
			Face face = face(run.family(), run.style(), run.size());
			if (s.first == null) s.first = face;
			for (byte b : run.text()) {
				s.codes[i] = b;
				s.faces[i] = face;
				s.widths[i] = b == 9 ? 0 : face.advance(b & 0xff);
				i++;
			}
		}
		byte[] ruler = paragraph.ruler();
		int status = AppleWorksGSSpreadSheetFileFilter.word(ruler, 2);
		s.alignment = status & 0xf0;
		s.spacing = status & 0x0f;
		s.customHeight = s.spacing == 0 && (status & 0x4000) != 0 ? ((status >> 8) & 0x3f) + 1 : 0;
		s.indent = AppleWorksGSSpreadSheetFileFilter.word(ruler, 8);
		int count = Math.min(10, AppleWorksGSSpreadSheetFileFilter.word(ruler, 6));
		s.tabs = new int[count][];
		for (int t = 0; t < count; t++) {
			s.tabs[t] = new int[] { AppleWorksGSSpreadSheetFileFilter.word(ruler, 12 + 4 * t),
					AppleWorksGSSpreadSheetFileFilter.word(ruler, 14 + 4 * t) };
		}
		java.util.Arrays.sort(s.tabs, (a, b) -> Integer.compare(a[0], b[0]));
		return s;
	}

	/** Where the pen goes at the tab at index i, which starts at x. */
	private static int tabTo(Shaped s, int i, int x) {
		int[] stop = null;
		for (int[] t : s.tabs) {
			if (t[0] > x) { stop = t; break; }
		}
		if (stop == null) return x + s.faces[i].advance(' ');
		if (stop[1] != 1 && stop[1] != 0xffff) return stop[0];	// a left stop
		int w = 0;
		for (int k = i + 1; k < s.codes.length && s.codes[k] != 9; k++) {
			if (stop[1] == 0xffff && s.codes[k] == '.') break;
			w += s.widths[k];
		}
		return Math.max(x, stop[0] - w);
	}

	/** The next line from start: its end, its height (spacing included) and its ascent. */
	private static int[] breakLine(Shaped s, int start, int width) {
		int n = s.codes.length;
		int end;
		if (start >= n) {
			end = n;
		} else {
			int x = start == 0 ? s.indent : 0, i = start, lastBreak = -1;
			while (i < n) {
				boolean space = s.codes[i] == ' ' || s.codes[i] == 9;
				int next = s.codes[i] == 9 ? tabTo(s, i, x) : x + s.widths[i];
				if (!space && next > width) break;
				x = next;
				i++;
				if (space) lastBreak = i;
			}
			end = i >= n ? n : lastBreak > start ? lastBreak : Math.max(i, start + 1);
			while (end < n && s.codes[end] == ' ') end++;
		}
		int height = 0, extra = 0, ascent = 0;
		for (int k = start; k < Math.max(end, start + 1); k++) {
			Face face = k < n ? s.faces[k] : s.first;
			height = Math.max(height, s.customHeight > 0
					? Math.max(s.customHeight, face.ascent() + face.descent()) : face.lineHeight());
			ascent = Math.max(ascent, face.ascent());
			int full = face.lineHeight() - face.descent();
			extra = Math.max(extra, s.spacing == 4 ? full : s.spacing == 2 ? (full + 1) / 2 : 0);
		}
		return new int[] { end, height + extra, ascent };
	}

	// ---- drawing

	/** Draws the lines set in a text frame, clipped to the frame. */
	private void frame(Page page, LayoutObject o) {
		List<Line> lines = frameLines.get(o);
		if (lines == null || lines.isEmpty()) return;
		int[] rect = textRect(o);
		int width = rect[3] - rect[1];
		Mask mask = new Mask(o.top(), o.left(), o.bottom(), o.right());
		for (Line line : lines) {
			Shaped s = line.paragraph();
			int count = line.end() - line.start();
			int baseline = rect[0] + line.y() + line.ascent();
			int[] xs = new int[count];
			int x = line.start() == 0 ? s.indent : 0, visibleEnd = x;
			for (int k = 0; k < count; k++) {
				int at = line.start() + k;
				xs[k] = x;
				x = s.codes[at] == 9 ? tabTo(s, at, x) : x + s.widths[at];
				if (s.codes[at] != ' ' && s.codes[at] != 9) visibleEnd = x;
			}
			int room = width - visibleEnd;
			if (s.alignment == 0x80 && !line.last() && room > 0) {
				justify(s, line, xs, room);
			} else if (room > 0 && (s.alignment == 0x20 || s.alignment == 0x40)) {
				int shift = s.alignment == 0x20 ? room / 2 : room;
				for (int k = 0; k < count; k++) xs[k] += shift;
			}
			// Each run of one face is drawn together, so an outline goes around its letters only.
			for (int k = 0; k < count; ) {
				Face face = s.faces[line.start() + k];
				Mask target = face.begin(mask);
				for (; k < count && s.faces[line.start() + k] == face; k++) {
					int at = line.start() + k;
					if (s.codes[at] != 9) face.glyph(target, s.codes[at] & 0xff, rect[1] + xs[k], baseline, s.widths[at]);
				}
				face.end(mask, target);
			}
		}
		mask.paint(page);
	}

	/**
	 * For full alignment: the room left at the end of the line is shared by the spaces before its
	 * last letter, the first spaces taking a pixel more when it does not divide evenly. A line
	 * with a tab is left as it is.
	 */
	private static void justify(Shaped s, Line line, int[] xs, int room) {
		int count = line.end() - line.start();
		int lastVisible = -1, spaces = 0;
		for (int k = 0; k < count; k++) {
			byte c = s.codes[line.start() + k];
			if (c == 9) return;
			if (c != ' ') lastVisible = k;
		}
		for (int k = 0; k < lastVisible; k++) {
			if (s.codes[line.start() + k] == ' ') spaces++;
		}
		if (spaces == 0) return;
		int moved = 0, seen = 0;
		for (int k = 0; k < count; k++) {
			xs[k] += moved;
			if (k < lastVisible && s.codes[line.start() + k] == ' ') {
				moved += room / spaces + (seen < room % spaces ? 1 : 0);
				seen++;
			}
		}
	}

	/** The page's number, in the object's font, from the rectangle's top left corner. */
	private void pageNumber(Page page, LayoutObject o) {
		Face face = face(o.word(26), o.record()[28] & 0xff, o.record()[29] & 0xff);
		Mask mask = new Mask(o.top(), o.left(), o.bottom(), o.right());
		Mask target = face.begin(mask);
		int x = o.left();
		for (char c : Integer.toString(page.number()).toCharArray()) {
			int w = face.advance(c);
			face.glyph(target, c, x, o.top() + face.ascent(), w);
			x += w;
		}
		face.end(mask, target);
		mask.paint(page);
	}

	/** A 640-mode pixel image, unscaled, clipped to the object's rectangle. */
	private static void picture(Page page, LayoutObject o) {
		byte[] data = o.picture();
		int[] size = pixelImageSize(data);
		if (size == null) return;
		Canvas canvas = page.canvas();
		for (int row = 0; row < size[1]; row++) {
			int y = o.top() + row;
			if (y >= o.bottom() || y < 0 || y >= page.height()) continue;
			for (int column = 0; column < size[0]; column++) {
				int x = o.left() + column;
				if (x >= o.right() || x < 0 || x >= canvas.width) continue;
				int value = (data[58 + row * size[2] + column / 4] >> (6 - 2 * (column % 4))) & 3;
				canvas.pixels[(page.top() + y) * canvas.width + x] = (byte) value;
			}
		}
	}

	/** The pixels letters set inside a rectangle; painted black on the page. */
	static final class Mask {
		final int top, left, width, height;
		final boolean[] bits;

		Mask(int top, int left, int bottom, int right) {
			this.top = top;
			this.left = left;
			this.width = Math.max(0, Math.min(right - left, MAXIMUM_WIDTH));
			this.height = Math.max(0, Math.min(bottom - top, MAXIMUM_HEIGHT));
			this.bits = new boolean[width * height];
		}

		Mask(Mask like) {
			this.top = like.top;
			this.left = like.left;
			this.width = like.width;
			this.height = like.height;
			this.bits = new boolean[width * height];
		}

		void set(int x, int y) {
			x -= left;
			y -= top;
			if (x >= 0 && y >= 0 && x < width && y < height) bits[y * width + x] = true;
		}

		boolean get(int x, int y) {
			x -= left;
			y -= top;
			return x >= 0 && y >= 0 && x < width && y < height && bits[y * width + x];
		}

		/** True when a pixel is set at or next to (x, y), diagonals included. */
		boolean near(int x, int y) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dx = -1; dx <= 1; dx++) {
					if (get(x + dx, y + dy)) return true;
				}
			}
			return false;
		}

		void paint(Page page) {
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					if (bits[y * width + x]) page.plot(left + x, top + y, BLACK);
				}
			}
		}
	}

	// ---- faces

	private Face face(int family, int style, int size) {
		String key = family + "/" + style + "/" + size;
		return faces.computeIfAbsent(key, k -> {
			int bits = style & 0x1f;
			IigsFontFileFilter.IigsFont font = fonts == null ? null : fonts.find(family, size, bits).orElse(null);
			return font != null ? new Face(new FontGlyphs(font), bits & ~font.style()) : new Face(new StandIn(size), bits);
		});
	}

	/** Glyph bitmaps and metrics, before any style is drawn. */
	interface Glyphs {
		int ascent();
		int descent();
		int lineHeight();
		int advance(int code);
		/** Calls back with each pixel of the glyph, relative to the pen at the baseline. */
		void pixels(int code, Pixel pixel);
	}

	interface Pixel { void at(int dx, int dy); }

	/** A QuickDraw II font's glyphs: the image's rows from the ascent above the baseline. */
	record FontGlyphs(IigsFontFileFilter.IigsFont font) implements Glyphs {
		public int ascent() { return font.ascent(); }
		public int descent() { return font.descent(); }
		/** Ascent, descent and leading, with at least one unit of leading, as AppleWorks GS sets lines. */
		public int lineHeight() { return font.ascent() + font.descent() + Math.max(1, font.leading()); }
		public int advance(int code) { return font.advance(code); }
		public void pixels(int code, Pixel pixel) {
			int origin = font.origin(code);
			for (int gy = 0; gy < font.fRectHeight(); gy++) {
				for (int gx = 0; gx < font.imageWidth(code); gx++) {
					if (font.pixel(code, gx, gy)) pixel.at(origin + gx, gy - font.ascent());
				}
			}
		}
	}

	/** Java's sans-serif at one and a half times the point size, drawn at twice the height. */
	static final class StandIn implements Glyphs {
		private final Font font;
		private final FontMetrics metrics;
		private final int ascent2, ascent, descent, lineHeight;
		private final Map<Integer, boolean[][]> cache = new HashMap<>();

		StandIn(int size) {
			size = Math.max(6, size);
			font = new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(size * 1.5f));
			BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_BYTE_BINARY);
			Graphics2D g = probe.createGraphics();
			metrics = g.getFontMetrics(font);
			g.dispose();
			ascent2 = (metrics.getAscent() + 1) & ~1;
			ascent = ascent2 / 2;
			descent = (metrics.getDescent() + 1) / 2;
			lineHeight = Math.max(size + 1, ascent + descent);
		}

		public int ascent() { return ascent; }
		public int descent() { return descent; }
		public int lineHeight() { return lineHeight; }

		private char character(int code) {
			return code < 0x80 ? (char) code
					: AppleWorksGSSpreadSheetFileFilter.text(new byte[] { (byte) code }, 0, 1).charAt(0);
		}

		public int advance(int code) {
			return metrics.charWidth(character(code));
		}

		public void pixels(int code, Pixel pixel) {
			boolean[][] rows = cache.computeIfAbsent(code, c -> {
				char ch = character(c);
				int w = Math.max(1, metrics.charWidth(ch) + font.getSize());
				int h = ascent2 + 2 * descent + 2;
				BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_BINARY);
				Graphics2D g = image.createGraphics();
				g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
				g.setFont(font);
				g.drawString(String.valueOf(ch), 0, ascent2);
				g.dispose();
				boolean[][] bits = new boolean[h / 2][w];
				for (int y = 0; y < h / 2 * 2; y++) {
					for (int x = 0; x < w; x++) {
						if ((image.getRGB(x, y) & 0xffffff) != 0) bits[y / 2][x] = true;
					}
				}
				return bits;
			});
			for (int y = 0; y < rows.length; y++) {
				for (int x = 0; x < rows[y].length; x++) {
					if (rows[y][x]) pixel.at(x, y - ascent);
				}
			}
		}
	}

	/**
	 * Glyphs and the style bits drawn on them as QuickDraw draws them: bold draws each glyph
	 * again one pixel to the right; italic shifts each row one pixel right for every two rows
	 * above the baseline (left below it); underline is a line across the advance on the second
	 * row below the baseline (the first when the descent is one row); outline draws the pixels
	 * around the letters and leaves the letters blank; shadow is the outline thickened one pixel
	 * right and down. The advance grows by 1 for bold, 1 for outline and 2 for shadow.
	 */
	static final class Face {
		private final Glyphs glyphs;
		private final boolean bold, italic, underline, outline, shadow;

		Face(Glyphs glyphs, int style) {
			this.glyphs = glyphs;
			bold = (style & 1) != 0;
			italic = (style & 2) != 0;
			underline = (style & 4) != 0;
			outline = (style & 8) != 0;
			shadow = (style & 16) != 0;
		}

		int ascent() { return glyphs.ascent(); }
		int descent() { return glyphs.descent(); }
		int lineHeight() { return glyphs.lineHeight(); }

		int advance(int code) {
			return glyphs.advance(code) + (bold ? 1 : 0) + (shadow ? 2 : outline ? 1 : 0);
		}

		/** Where a run's letters are drawn: the mask, or for outline and shadow a mask of their own. */
		Mask begin(Mask mask) {
			return outline || shadow ? new Mask(mask) : mask;
		}

		/** Draws one character with the pen at x on the baseline; width is its advance. */
		void glyph(Mask target, int code, int x, int baseline, int width) {
			glyphs.pixels(code, (dx, dy) -> {
				int shift = italic ? Math.floorDiv(-1 - dy, 2) : 0;
				target.set(x + dx + shift, baseline + dy);
				if (bold) target.set(x + dx + shift + 1, baseline + dy);
			});
			if (underline) {
				int y = baseline + (glyphs.descent() >= 2 ? 1 : 0);
				for (int k = 0; k < width; k++) target.set(x + k, y);
			}
		}

		/** For outline and shadow, sets the pixels around the run's letters in the mask. */
		void end(Mask mask, Mask target) {
			if (target == mask) return;
			for (int y = mask.top; y < mask.top + mask.height; y++) {
				for (int x = mask.left; x < mask.left + mask.width; x++) {
					if (target.get(x, y)) continue;
					if (target.near(x, y) || (shadow && target.near(x - 1, y - 1))) mask.set(x, y);
				}
			}
		}
	}
}
