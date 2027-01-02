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

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Draws an AppleWorks GS graphics document (ProDOS type $53, auxiliary type $8010) as a picture,
 * at least 640 by 200 pixels (super hi-res 640 mode), each line shown twice so the shapes keep
 * their proportions.
 * <p>
 * File layout (AppleWorks GS 1.1). All numbers are little-endian:
 * <ul>
 * <li>$02, word: $011A; $11A, word: $0100. $38: sixteen color words ($0RGB).</li>
 * <li>$12C, word: the number of objects, then the objects, back to front.</li>
 * <li>An object is a 36-byte record: kind (1 group, 2 line, 3 rectangle, 4 round rectangle,
 *     5 oval, 6 arc, 7 polygon, 8 text, 9 bitmap, 10 region), flags, bounds (top, left, bottom,
 *     right), pen and fill color numbers, pen height and width, then 18 bytes of shape data:
 *     the shape rectangle; for a round rectangle the corner height and width; for an arc its
 *     angle and start angle; for a line the end and start points; for a bitmap, at +34, the
 *     transfer mode.</li>
 * <li>A group is followed by a member count and its members. From kind 7 on, a nonzero
 *     handle at +26 and at +30 means a length dword and that many bytes follow, in that order:
 *     the polygon, the text (font family, style, size, color, then the characters from byte 7)
 *     or the bitmap's mask region; then the painted region or the bitmap's pixels (row bytes
 *     at 6, the pixel rectangle at 8, rows of two bits a pixel from 16).</li>
 * </ul>
 * Color numbers: 0 none, 1 black, 2 white, 3 to 16 the fourteen other 640-mode dither values,
 * and 17 to 136 the two-value mixes (0,1), (0,2) ... (14,15), drawn as a checkerboard of cells
 * two pixels wide and one line high.
 * <p>
 * Apple published no layout for this file type. This layout, the palette numbering and the
 * drawing rules were worked out from documents AppleWorks GS 1.1 drew and saved. The 640-mode
 * color rule, pen modes and the region format follow the Apple IIGS Toolbox Reference
 * (QuickDraw II). Objects are drawn only where they fall on the canvas.
 * <p>
 * Text names a QuickDraw II font (family number, style, point size), but the IIgs fonts are
 * not part of the file. When the caller supplies them ({@link #setFonts}) and one has the
 * family and the exact size, the letters are drawn from its glyph bitmaps, with the styles the
 * font does not hold itself drawn the way QuickDraw II is understood to draw them (see
 * {@code fontText}). Otherwise they are drawn in a stand-in font.
 */
public class AppleWorksGSGraphicsFileFilter implements FileFilter {
	private static final int COLOR_TABLE = 0x38;
	private static final int OBJECT_COUNT = 0x12C;
	private static final int RECORD_SIZE = 36;
	private static final int GROUP = 1, LINE = 2, RECTANGLE = 3, ROUND_RECTANGLE = 4, OVAL = 5, ARC = 6,
			POLYGON = 7, TEXT = 8, BITMAP = 9, REGION = 10;
	private static final int FIRST_MIX = 17, LAST_MIX = 136;
	private static final int MAXIMUM_DEPTH = 32;
	private static final int MAXIMUM_SIZE = 4096;	// pixels across or down; documents are page-sized

	private static final AppleImage referenceImage = AppleImage.create(1, 1);

	private IigsFontLibrary fonts;

	public AppleWorksGSGraphicsFileFilter() {
	}

	public AppleWorksGSGraphicsFileFilter(IigsFontLibrary fonts) {
		this.fonts = fonts;
	}

	/** The fonts text is drawn with when one matches; null (the default) for the stand-in font. */
	public void setFonts(IigsFontLibrary fonts) {
		this.fonts = fonts;
	}

	/** One object as read from the file. */
	record Shape(int kind, int top, int left, int bottom, int right, int pen, int fill, int penHeight,
			int penWidth, byte[] record, byte[] dataA, byte[] dataB, List<Shape> members) {
		int word(int offset) { return (short) ((record[offset] & 0xff) | (record[offset + 1] << 8)); }
	}

	/** A document: its color table and its objects. */
	record Document(int[] colors, List<Shape> objects) {}

	@Override
	public byte[] filter(FileEntry fileEntry) {
		Canvas canvas;
		try {
			canvas = render(read(fileEntry.getFileData()), fonts);
		} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
			// Not a layout this reader knows: show the bytes instead.
			return new BinaryFileFilter().filter(fileEntry);
		}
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

	@Override
	public String getSuggestedFileName(FileEntry fileEntry) {
		return fileEntry.getFilename() + "." + referenceImage.getFileExtension().toLowerCase();
	}

	/**
	 * Reads a graphics document.
	 * @throws IllegalArgumentException when the file does not have the expected layout
	 */
	static Document read(byte[] data) {
		if (data.length < OBJECT_COUNT + 2 || data[2] != 0x1A || data[3] != 0x01 || data[0x11A] != 0 || data[0x11B] != 1) {
			throw new IllegalArgumentException("Not an AppleWorks GS graphics document.");
		}
		int[] colors = new int[16];
		for (int i = 0; i < 16; i++) {
			colors[i] = AppleWorksGSSpreadSheetFileFilter.word(data, COLOR_TABLE + 2 * i);
		}
		int[] position = { OBJECT_COUNT + 2 };
		List<Shape> objects = readObjects(data, position, AppleWorksGSSpreadSheetFileFilter.word(data, OBJECT_COUNT), 0);
		return new Document(colors, objects);
	}

	private static List<Shape> readObjects(byte[] data, int[] position, int count, int depth) {
		if (depth > MAXIMUM_DEPTH) {
			throw new IllegalArgumentException("Groups are nested too deep.");
		}
		List<Shape> objects = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			int p = position[0];
			if (p + RECORD_SIZE > data.length) {
				throw new IllegalArgumentException("An object runs past the end of the file.");
			}
			byte[] record = java.util.Arrays.copyOfRange(data, p, p + RECORD_SIZE);
			int kind = record[0] & 0xff;
			if (kind < GROUP || kind > REGION) {
				throw new IllegalArgumentException("Unknown object type " + kind + ".");
			}
			position[0] += RECORD_SIZE;
			byte[] dataA = null, dataB = null;
			List<Shape> members = List.of();
			if (kind == GROUP) {
				if (position[0] + 2 > data.length) {
					throw new IllegalArgumentException("A group's member count is missing.");
				}
				int memberCount = AppleWorksGSSpreadSheetFileFilter.word(data, position[0]);
				position[0] += 2;
				members = readObjects(data, position, memberCount, depth + 1);
			} else if (kind >= POLYGON) {
				if (AppleWorksGSSpreadSheetFileFilter.dword(record, 26) != 0) dataA = block(data, position);
				if (AppleWorksGSSpreadSheetFileFilter.dword(record, 30) != 0) dataB = block(data, position);
			}
			Shape shape = new Shape(kind, signed(record, 2), signed(record, 4), signed(record, 6), signed(record, 8),
					AppleWorksGSSpreadSheetFileFilter.word(record, 10), AppleWorksGSSpreadSheetFileFilter.word(record, 12),
					AppleWorksGSSpreadSheetFileFilter.word(record, 14), AppleWorksGSSpreadSheetFileFilter.word(record, 16),
					record, dataA, dataB, members);
			objects.add(shape);
		}
		return objects;
	}

	private static byte[] block(byte[] data, int[] position) {
		int p = position[0];
		if (p + 4 > data.length) {
			throw new IllegalArgumentException("A data length is missing.");
		}
		long length = AppleWorksGSSpreadSheetFileFilter.dword(data, p);
		if (length > data.length - p - 4) {
			throw new IllegalArgumentException("A data block runs past the end of the file.");
		}
		position[0] = p + 4 + (int) length;
		return java.util.Arrays.copyOfRange(data, p + 4, p + 4 + (int) length);
	}

	private static int signed(byte[] data, int offset) {
		return (short) AppleWorksGSSpreadSheetFileFilter.word(data, offset);
	}

	/** Draws the document, back to front, on a white page of at least 640 by 200 pixels. */
	static Canvas render(Document document) {
		return render(document, null);
	}

	/** Draws the document; text uses a font from the library when one matches. */
	static Canvas render(Document document, IigsFontLibrary fonts) {
		int width = 640, height = 200;
		for (Shape shape : document.objects()) {
			width = Math.max(width, shape.right());
			height = Math.max(height, shape.bottom());
		}
		Canvas canvas = new Canvas(Math.min(width, MAXIMUM_SIZE), Math.min(height, MAXIMUM_SIZE), document.colors());
		canvas.fonts = fonts;
		for (Shape shape : document.objects()) {
			canvas.draw(shape);
		}
		return canvas;
	}

	/** The dither value (0 to 15) a color number shows at column x, line y; -1 for none. */
	static int ditherValue(int color, int x, int y) {
		if (color == 0) return -1;
		if (color == 1) return 0;
		if (color == 2) return 15;
		if (color <= 16) return color - 2;
		if (color > LAST_MIX) return -1;
		int k = color - FIRST_MIX;
		for (int a = 0; a < 15; a++) {
			if (k < 15 - a) {
				return (((x >> 1) + y) & 1) == 0 ? a : a + 1 + k;
			}
			k -= 15 - a;
		}
		return -1;
	}

	/** 640-mode pixels (two bits each) and the color table they are shown with. */
	static class Canvas {
		final int width, height;
		final byte[] pixels;
		private final int[] colors;
		private IigsFontLibrary fonts;

		Canvas(int width, int height, int[] colors) {
			this.width = width;
			this.height = height;
			this.colors = colors;
			this.pixels = new byte[width * height];
			java.util.Arrays.fill(pixels, (byte) 3);	// white
		}

		int pixel(int x, int y) { return pixels[y * width + x]; }

		/** The RGB of a pixel: its column picks one of four groups of the color table. */
		int rgb(int x, int y) {
			int group = switch (x & 3) { case 0 -> 8; case 1 -> 12; case 2 -> 0; default -> 4; };
			int c = colors[group + pixel(x, y)];
			return ((c >> 8 & 15) * 17) << 16 | ((c >> 4 & 15) * 17) << 8 | (c & 15) * 17;
		}

		void plot(int x, int y, int color) {
			if (color == 0 || x < 0 || y < 0 || x >= width || y >= height) return;
			int value = ditherValue(color, x, y);
			if (value < 0) value = 3;	// outside the palette
			pixels[y * width + x] = (byte) ((x & 1) == 0 ? value >> 2 : value & 3);
		}

		void draw(Shape o) {
			switch (o.kind()) {
			case GROUP -> o.members().forEach(this::draw);
			case RECTANGLE -> shape(o, (x, y, t, l, b, r) -> true);
			case OVAL -> shape(o, Canvas::inOval);
			case ROUND_RECTANGLE -> {
				int cornerHeight = o.word(26), cornerWidth = o.word(28);
				shape(o, (x, y, t, l, b, r) -> inRound(x, y, t, l, b, r,
						Math.max(0, cornerWidth - 2 * (l - o.left())), Math.max(0, cornerHeight - 2 * (t - o.top()))));
			}
			case ARC -> arc(o);
			case LINE -> line(o.word(24), o.word(22), o.word(20), o.word(18), o);
			case POLYGON -> polygon(o);
			case REGION -> {
				if (o.dataB() != null) {
					for (int[] span : regionSpans(o.dataB())) {
						for (int x = Math.max(span[1], 0); x < Math.min(span[2], width); x++) plot(x, span[0], o.fill());
					}
				}
			}
			case BITMAP -> bitmap(o);
			case TEXT -> text(o);
			default -> { }
			}
		}

		interface Inside { boolean test(int x, int y, int top, int left, int bottom, int right); }

		static boolean inOval(int x, int y, int top, int left, int bottom, int right) {
			int w = right - left, h = bottom - top;
			if (w <= 0 || h <= 0) return false;
			double dx = (x + 0.5 - (left + right) / 2.0) / (w / 2.0), dy = (y + 0.5 - (top + bottom) / 2.0) / (h / 2.0);
			return dx * dx + dy * dy <= 1.0;
		}

		static boolean inRound(int x, int y, int top, int left, int bottom, int right, int cornerWidth, int cornerHeight) {
			if (x < left || x >= right || y < top || y >= bottom) return false;
			double rx = Math.min(cornerWidth, right - left) / 2.0, ry = Math.min(cornerHeight, bottom - top) / 2.0;
			double px = x + 0.5, py = y + 0.5;
			double cx = px < left + rx ? left + rx : px > right - rx ? right - rx : px;
			double cy = py < top + ry ? top + ry : py > bottom - ry ? bottom - ry : py;
			if (cx == px || cy == py) return true;
			double dx = (px - cx) / rx, dy = (py - cy) / ry;
			return dx * dx + dy * dy <= 1.0;
		}

		/** Fills the shape, then frames it with the pen inside its bounds. */
		private void shape(Shape o, Inside inside) {
			int t = o.top(), l = o.left(), b = Math.min(o.bottom(), height), r = Math.min(o.right(), width);
			int it = t + o.penHeight(), il = l + o.penWidth(), ib = o.bottom() - o.penHeight(), ir = o.right() - o.penWidth();
			for (int y = Math.max(t, 0); y < b; y++) {
				for (int x = Math.max(l, 0); x < r; x++) {
					if (!inside.test(x, y, o.top(), o.left(), o.bottom(), o.right())) continue;
					boolean core = x >= il && x < ir && y >= it && y < ib && inside.test(x, y, it, il, ib, ir);
					plot(x, y, core ? o.fill() : o.pen() == 0 ? o.fill() : o.pen());
				}
			}
		}

		private void arc(Shape o) {
			int t = o.word(18), l = o.word(20), b = o.word(22), r = o.word(24);
			int angle = o.word(26), start = o.word(28);
			int it = t + o.penHeight(), il = l + o.penWidth(), ib = b - o.penHeight(), ir = r - o.penWidth();
			double cx = (l + r) / 2.0, cy = (t + b) / 2.0;
			for (int y = Math.max(t, 0); y < Math.min(b, height); y++) {
				for (int x = Math.max(l, 0); x < Math.min(r, width); x++) {
					if (!inOval(x, y, t, l, b, r)) continue;
					// QuickDraw angles: 0 is straight up, clockwise, in the oval's own proportions.
					double a = Math.toDegrees(Math.atan2((x + 0.5 - cx) / (r - l), -(y + 0.5 - cy) / (b - t)));
					double turn = ((a - start) % 360 + 360) % 360;
					if (turn > angle) continue;
					plot(x, y, inOval(x, y, it, il, ib, ir) ? o.fill() : o.pen() == 0 ? o.fill() : o.pen());
				}
			}
		}

		private void line(int x1, int y1, int x2, int y2, Shape o) {
			int dx = Math.abs(x2 - x1), dy = Math.abs(y2 - y1), sx = x1 < x2 ? 1 : -1, sy = y1 < y2 ? 1 : -1, err = dx - dy;
			int x = x1, y = y1;
			for (int steps = 0; steps <= dx + dy + 1; steps++) {
				// The pen's rectangle, clipped to the canvas.
				for (int py = Math.max(0, -y); py < Math.min(Math.max(1, o.penHeight()), height - y); py++) {
					for (int px = Math.max(0, -x); px < Math.min(Math.max(1, o.penWidth()), width - x); px++) {
						plot(x + px, y + py, o.pen());
					}
				}
				if (x == x2 && y == y2) break;
				int e2 = 2 * err;
				if (e2 > -dy) { err -= dy; x += sx; }
				if (e2 < dx) { err += dx; y += sy; }
			}
		}

		private void polygon(Shape o) {
			byte[] data = o.dataA();
			if (data == null || data.length < 10) return;
			List<int[]> points = new ArrayList<>();	// x, y
			for (int p = 10; p + 4 <= data.length; p += 4) {
				points.add(new int[] { signed(data, p + 2), signed(data, p) });
			}
			if (points.size() < 2) return;
			for (int y = Math.max(o.top(), 0); y < Math.min(o.bottom(), height); y++) {
				for (int x = Math.max(o.left(), 0); x < Math.min(o.right(), width); x++) {
					boolean inside = false;
					double px = x + 0.5, py = y + 0.5;
					for (int i = 0, j = points.size() - 1; i < points.size(); j = i++) {
						int[] pi = points.get(i), pj = points.get(j);
						if ((pi[1] > py) != (pj[1] > py)
								&& px < (double) (pj[0] - pi[0]) * (py - pi[1]) / (pj[1] - pi[1]) + pi[0]) {
							inside = !inside;
						}
					}
					if (inside) plot(x, y, o.fill());
				}
			}
			for (int i = 0; i + 1 < points.size(); i++) {
				line(points.get(i)[0], points.get(i)[1], points.get(i + 1)[0], points.get(i + 1)[1], o);
			}
		}

		private void bitmap(Shape o) {
			byte[] pixelsData = o.dataB();
			if (pixelsData == null || pixelsData.length < 16) return;
			int rowBytes = AppleWorksGSSpreadSheetFileFilter.word(pixelsData, 6);
			java.util.Set<Long> mask = null;
			if (o.dataA() != null && o.dataA().length > 10) {
				mask = new java.util.HashSet<>();
				for (int[] span : regionSpans(o.dataA())) {
					if (span[0] < 0 || span[0] >= height) continue;
					for (int x = Math.max(span[1], 0); x < Math.min(span[2], width); x++) {
						mask.add(((long) span[0] << 32) | (x & 0xffffffffL));
					}
				}
			}
			int mode = o.word(34);
			// Only the part of the bitmap on the canvas is visited.
			int lastRow = Math.min(o.bottom(), height) - o.top(), lastColumn = Math.min(o.right(), width) - o.left();
			for (int row = Math.max(0, -o.top()); row < lastRow; row++) {
				for (int column = Math.max(0, -o.left()); column < lastColumn; column++) {
					int x = o.left() + column, y = o.top() + row;
					long at = 16L + (long) row * rowBytes + column / 4;
					if (x < 0 || y < 0 || x >= width || y >= height || at >= pixelsData.length) continue;
					if (mask != null && !mask.contains(((long) y << 32) | (x & 0xffffffffL))) continue;
					int source = (pixelsData[(int) at] >> (6 - 2 * (column % 4))) & 3, under = pixels[y * width + x];
					pixels[y * width + x] = (byte) switch (mode) {
						case 1 -> under | source;
						case 2 -> under ^ source;
						case 3 -> under & ~source & 3;
						default -> source;
					};
				}
			}
		}

		/**
		 * The box in the fill color, then the letters in the pen color: in the IIgs font the
		 * text names when the library has it, else in a stand-in font. For the stand-in, each
		 * line of the picture is shown twice, so the letters are drawn at twice the height and
		 * every two of their rows become one line.
		 */
		private void text(Shape o) {
			byte[] data = o.dataA();
			if (data == null || data.length < 7) return;
			// Only the part of the box on the canvas is drawn.
			int visibleTop = Math.max(o.top(), 0), visibleLeft = Math.max(o.left(), 0);
			int visibleBottom = Math.min(o.bottom(), height), visibleRight = Math.min(o.right(), width);
			if (visibleBottom <= visibleTop || visibleRight <= visibleLeft) return;
			for (int y = visibleTop; y < visibleBottom; y++) {
				for (int x = visibleLeft; x < visibleRight; x++) plot(x, y, o.fill());
			}
			if (fontText(o, data)) return;
			String text = AppleWorksGSSpreadSheetFileFilter.text(data, 7, data.length - 7);
			String[] lines = text.replace('\r', '\n').split("\n");
			int size = Math.max(6, data[3] & 0xff);
			int boxWidth = Math.max(1, o.right() - o.left());
			int visibleWidth = visibleRight - visibleLeft, visibleHeight = visibleBottom - visibleTop;
			BufferedImage letters = new BufferedImage(visibleWidth, 2 * visibleHeight, BufferedImage.TYPE_BYTE_BINARY);
			Graphics2D g = letters.createGraphics();
			g.translate(o.left() - visibleLeft, 2 * (o.top() - visibleTop));
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
			// Close to the width of the IIgs fonts in 640 mode; a line that would still run past
			// its box, which AppleWorks GS sized for its own font, is squeezed to fit.
			g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(size * 1.5f)));
			int ascent = g.getFontMetrics().getAscent();
			int lineHeight = 2 * (size + 1);
			for (int i = 0; i < lines.length; i++) {
				int lineWidth = g.getFontMetrics().stringWidth(lines[i]);
				java.awt.geom.AffineTransform saved = g.getTransform();
				if (lineWidth > boxWidth - 2) {
					g.translate(1, 0);
					g.scale((boxWidth - 2) / (double) lineWidth, 1);
					g.drawString(lines[i], 0, ascent + i * lineHeight);
				} else {
					g.drawString(lines[i], 1, ascent + i * lineHeight);
				}
				g.setTransform(saved);
			}
			g.dispose();
			int pen = o.pen() == 0 ? 1 : o.pen();
			for (int y = 0; y < visibleHeight; y++) {
				for (int x = 0; x < visibleWidth; x++) {
					boolean dot = (letters.getRGB(x, 2 * y) & 0xffffff) != 0 || (letters.getRGB(x, 2 * y + 1) & 0xffffff) != 0;
					if (dot) plot(visibleLeft + x, visibleTop + y, pen);
				}
			}
		}

		/**
		 * Draws the text from a QuickDraw II font's glyph bitmaps, when the library has the font
		 * (family word at 0, style byte at 2, size byte at 3). Each line ($0D) starts at the box's
		 * left edge; the first baseline is the font's leading plus its ascent below the box's top,
		 * as in bitmaps AppleWorks GS 1.1 drew of its own text objects, and lines are
		 * ascent + descent + leading apart. Letters are clipped to the box and the canvas. A
		 * character the font lacks gets its missing-symbol glyph.
		 * <p>
		 * Style bits the chosen font does not hold itself are drawn as QuickDraw II is understood
		 * to draw them:
		 * bold draws each glyph again one pixel to the right; italic shifts each glyph row one
		 * pixel right for every two rows above the baseline (left below it); underline is a line
		 * across the whole advance on the second row below the baseline (the first when the
		 * font's descent is a single row; it does not skip descenders); outline draws the pixels around the letters and leaves the letters
		 * blank; shadow is the outline thickened one pixel right and down. Each character's
		 * advance grows by 1 for bold, 1 for outline and 2 for shadow.
		 * @return false, drawing nothing, when there is no library or no matching font
		 */
		private boolean fontText(Shape o, byte[] data) {
			if (fonts == null) return false;
			int style = data[2] & 0x1f, size = data[3] & 0xff;
			IigsFontFileFilter.IigsFont font = fonts.find(AppleWorksGSSpreadSheetFileFilter.word(data, 0), size, style).orElse(null);
			if (font == null) return false;
			int drawn = style & ~font.style();
			boolean bold = (drawn & 1) != 0, italic = (drawn & 2) != 0, underline = (drawn & 4) != 0;
			boolean outline = (drawn & 8) != 0, shadow = (drawn & 16) != 0;
			int extra = (bold ? 1 : 0) + (shadow ? 2 : outline ? 1 : 0);
			int boxWidth = Math.max(1, o.right() - o.left()), boxHeight = Math.max(1, o.bottom() - o.top());
			// Only the part of the box on the canvas is drawn; the mask covers that part (in box
			// coordinates, from firstX and firstY) and a margin around it, as letters just outside
			// can outline pixels inside.
			final int margin = 2;
			int firstX = Math.max(0, -o.left()), lastX = Math.min(boxWidth, width - o.left());
			int firstY = Math.max(0, -o.top()), lastY = Math.min(boxHeight, height - o.top());
			if (lastX <= firstX || lastY <= firstY) return true;
			int maskWidth = lastX - firstX + 2 * margin, maskHeight = lastY - firstY + 2 * margin;
			int maskLeft = firstX - margin, maskTop = firstY - margin;
			boolean[] mask = new boolean[maskWidth * maskHeight];
			int lineHeight = Math.max(1, font.lineHeight());
			int lineTop = font.leading();
			int pen = 0;
			for (int i = 7; i <= data.length && lineTop < lastY + margin; i++) {
				int code = i < data.length ? data[i] & 0xff : 0x0d;
				if (code == 0x0d || code == 0x0a) {
					if (underline) {
						int y = lineTop + font.ascent() + (font.descent() >= 2 ? 1 : 0);
						for (int x = 0; x < pen; x++) set(mask, maskWidth, maskHeight, x - maskLeft, y - maskTop);
					}
					lineTop += lineHeight;
					pen = 0;
					continue;
				}
				int glyphX = pen + font.origin(code);
				for (int gy = 0; gy < font.fRectHeight(); gy++) {
					int shift = italic ? Math.floorDiv(font.ascent() - 1 - gy, 2) : 0;
					for (int gx = 0; gx < font.imageWidth(code); gx++) {
						if (!font.pixel(code, gx, gy)) continue;
						int x = glyphX + gx + shift - maskLeft, y = lineTop + gy - maskTop;
						set(mask, maskWidth, maskHeight, x, y);
						if (bold) set(mask, maskWidth, maskHeight, x + 1, y);
					}
				}
				pen += font.advance(code) + extra;
			}
			if (outline || shadow) {
				boolean[] around = new boolean[mask.length];
				for (int y = 0; y < maskHeight; y++) {
					for (int x = 0; x < maskWidth; x++) {
						if (mask[y * maskWidth + x]) continue;
						around[y * maskWidth + x] = near(mask, maskWidth, maskHeight, x, y)
								|| (shadow && near(mask, maskWidth, maskHeight, x - 1, y - 1));
					}
				}
				mask = around;
			}
			int color = o.pen() == 0 ? 1 : o.pen();
			for (int y = firstY; y < lastY; y++) {
				for (int x = firstX; x < lastX; x++) {
					if (mask[(y - maskTop) * maskWidth + x - maskLeft]) plot(o.left() + x, o.top() + y, color);
				}
			}
			return true;
		}

		private static void set(boolean[] mask, int maskWidth, int maskHeight, int x, int y) {
			if (x >= 0 && y >= 0 && x < maskWidth && y < maskHeight) mask[y * maskWidth + x] = true;
		}

		/** True when the mask has a pixel at or next to (x, y), diagonals included. */
		private static boolean near(boolean[] mask, int maskWidth, int maskHeight, int x, int y) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dx = -1; dx <= 1; dx++) {
					int nx = x + dx, ny = y + dy;
					if (nx >= 0 && ny >= 0 && nx < maskWidth && ny < maskHeight && mask[ny * maskWidth + nx]) return true;
				}
			}
			return false;
		}
	}

	/**
	 * The spans of a QuickDraw II region (y, left, right): a size word, the bounding rectangle,
	 * then rows of a line number and the columns where inside and outside swap, each row and the
	 * list ended by $3FFF. A region of only the rectangle is the whole rectangle.
	 */
	static List<int[]> regionSpans(byte[] region) {
		List<int[]> spans = new ArrayList<>();
		if (region.length < 10) return spans;
		int top = signed(region, 2), left = signed(region, 4), bottom = signed(region, 6), right = signed(region, 8);
		if (region.length == 10) {
			for (int y = top; y < bottom; y++) spans.add(new int[] { y, left, right });
			return spans;
		}
		TreeSet<Integer> on = new TreeSet<>();
		int p = 10, current = top;
		while (p + 2 <= region.length) {
			int rowY = signed(region, p);
			p += 2;
			int next = rowY == 0x3FFF ? bottom : rowY;
			Integer[] edges = on.toArray(new Integer[0]);
			for (int y = current; y < next && y - top < MAXIMUM_SIZE; y++) {
				for (int i = 0; i + 1 < edges.length; i += 2) spans.add(new int[] { y, edges[i], edges[i + 1] });
			}
			if (rowY == 0x3FFF) break;
			current = rowY;
			while (p + 2 <= region.length) {
				int x = signed(region, p);
				p += 2;
				if (x == 0x3FFF) break;
				if (!on.remove(x)) on.add(x);
			}
		}
		return spans;
	}
}
