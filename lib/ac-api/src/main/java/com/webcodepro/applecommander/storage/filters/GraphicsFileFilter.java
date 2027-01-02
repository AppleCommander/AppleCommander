/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2002-2022 by Robert Greene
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
import com.webcodepro.applecommander.util.AppleUtil;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Filter the given file as if it were a graphics image.
 * <p>
 * Address for Apple2 HGR/DHR address is calculated from an observation of a pattern:<br>
 * line number bits:  87654321<br>
 * 87 are multiplied by 0x0028<br>
 * 65 are multiplied by 0x0100<br>
 * 4 is multiplied by 0x0080<br>
 * 321 are multiplied by 0x0400
 * <p>
 * HGR bit values ignore the high bit, as that switches the "palette", and for B&amp;W mode,
 * the bit does nothing.  The other 7 bits simply toggle the pixel on or off.  Double hires
 * does not follow this - it uses a real 4 bit value, but the high bit is still ignored for
 * graphics (hence, the 560 instead of 640 resolution).
 * <p>
 * SHR has been implemented in "16 color" mode as well as 3200 color mode.  Note that
 * 16 color mode is really 16 palettes of 16 colors while 3200 color mode is 200
 * palettes of 16 colors (one palette per line).  Paintworks packed pictures,
 * Apple Preferred Format pictures, and packed 3200 color pictures are also read.
 * <p>
 * Lo-res and double lo-res screens and Print Shop graphics (one color and Print
 * Shop GS color) are drawn as well.
 * <p>
 * NOTE: The design is feeling kludgy.  There are 6 distinct variations - possibly a
 * subclass is needed to interpret the various graphic image or some such redesign.
 * <p>
 * Date created: Nov 3, 2002 12:06:36 PM
 * @author Rob Greene
 */
public class GraphicsFileFilter implements FileFilter {
	public static final int MODE_HGR_BLACK_AND_WHITE = 1;
	public static final int MODE_HGR_COLOR = 2;
	public static final int MODE_DHR_BLACK_AND_WHITE = 3;
	public static final int MODE_DHR_COLOR = 4;
	public static final int MODE_SHR_16 = 5;
	public static final int MODE_SHR_3200 = 6;
	public static final int MODE_QUICKDRAW2_ICON = 7;
	/** Paintworks packed picture: ProDOS $C0/$0000. */
	public static final int MODE_SHR_PAINTWORKS = 8;
	/** Apple Preferred Format picture: ProDOS $C0/$0002. */
	public static final int MODE_SHR_APPLE_PREFERRED = 9;
	/** Packed 3200 color picture: ProDOS $F1/$0004 (as DreamGrafix saves it) or $C0/$0004. */
	public static final int MODE_SHR_3200_PACKED = 10;

	/** Size of an unpacked 3200 color picture: 200 lines of pixels plus 200 palettes. */
	private static final int SHR_3200_SIZE = 38400;
	/** A Paintworks picture starts with a palette, background color, and patterns. */
	private static final int PAINTWORKS_HEADER_SIZE = 0x222;
	/** The tallest Paintworks page. */
	private static final int PAINTWORKS_MAX_LINES = 396;
	/** Largest Apple Preferred Format picture rendered: 1280 pixels (640 mode) by 1024 lines. */
	private static final int APF_MAX_BYTES_PER_LINE = 320;
	private static final int APF_MAX_LINES = 1024;

	/** Palette entry added to each 640-mode pixel, by its position in the byte (0 = bits 7-6). */
	private static final int[] PALETTE_640_OFFSETS = { 8, 12, 0, 4 };
	
	private int mode = MODE_HGR_COLOR;
	
	private static final AppleImage referenceImage = AppleImage.create(1,1);
	
	/**
	 * Constructor for GraphicsFileFilter.
	 */
	public GraphicsFileFilter() {
		super();
	}
	
	/**
	 * Indicate if a codec is available (assist with interface requirements).
	 */
	public static boolean isCodecAvailable() {
		return referenceImage != null;
	}

	/**
	 * Filter the file data and produce an image.
	 * @see com.webcodepro.applecommander.storage.FileFilter#filter(FileEntry)
	 */
	public byte[] filter(FileEntry fileEntry) {
		byte[] fileData = fileEntry.getFileData();
		AppleImage image = null;
		if (isLoresMode() || isDoubleLoresMode() || isPrintShopMode() || isPrintShopPartMode()) {
			try {
				image = isPrintShopPartMode() ? buildPrintShopPartImage(fileData, printShopAuxType)
						: isPrintShopMode() ? buildPrintShopImage(fileData, isPrintShopColorMode())
						: buildLoresImage(fileData, isDoubleLoresMode());
			} catch (IllegalArgumentException | IndexOutOfBoundsException ex) {
				// Too short or otherwise not a picture of this kind: show the bytes instead.
				return new BinaryFileFilter().filter(fileEntry);
			}
			return saveImage(image);
		}
		if (isPaintworksMode() || isApplePreferredMode()) {
			try {
				image = isPaintworksMode() ? buildPaintworksImage(fileData)
						: buildApplePreferredImage(fileData);
			} catch (IllegalArgumentException | IndexOutOfBoundsException ex) {
				// Not a picture of this kind (or damaged); nothing to show.
				return new byte[0];
			}
		} else if (isHiresColorMode()) {
			image = AppleImage.create(280, 192);
		} else if (isDoubleHiresMode()) {
			image = AppleImage.create(560, 192*2);
		} else if (isSuperHiresMode() || isSuperHires3200PackedMode()) {
			image = AppleImage.create(640, 400);
		} else if (isQuickDraw2Icon()) {
			// Build later...
		} else {
			return new byte[0];
		}
		if (isPaintworksMode() || isApplePreferredMode()) {
			// Already drawn above.
		} else if (isQuickDraw2Icon()) {
			AppleImage[] icons = buildQuickDraw2Icons(fileEntry);
			int width = 0;
			for (int i=0; i<icons.length; i+=2) {
				width+= icons[i].getWidth();
			}
			int height = icons[0].getHeight() + icons[1].getHeight();
			image = AppleImage.create(width, height);
			int x = 0;
			for (int i=0; i<icons.length; i++) {
				if (i % 2 == 0) {		// the actual icon
					copyImage(image, icons[i], x, 0);
				} else {				// the mask - note that height and width is 
										// assumed to be same between icon and its mask
					copyImage(image, icons[i], x, icons[i].getHeight());
					x+= icons[i].getWidth();
				}
			}
		} else if (isSuperHiresMode() || isSuperHires3200PackedMode()) {
			if (isSuperHires3200PackedMode()) {
				// The whole file is PackBytes data that unpacks to the $C1/$0002 layout.
				try {
					fileData = Arrays.copyOf(AppleUtil.unpackBytes(fileData), SHR_3200_SIZE);
				} catch (IndexOutOfBoundsException ex) {
					return new byte[0];
				}
			} else if (fileData.length < 32767) {	// leaves 1 byte of leeway
				try {
					fileData = AppleUtil.unpackBytes(fileData);
				} catch (IndexOutOfBoundsException ex) {
					return new byte[0];		// the PackBytes stream ends inside a run
				}
				if (fileData.length == 0) {
					return new byte[0];
				}
			}
			if (!usesLinePalettes() && fileData.length < 32768) {
				// A screen cut short draws black past its end.
				fileData = Arrays.copyOf(fileData, 32768);
			}
			int base = 0;
			int palletteOffset = usesLinePalettes() ? 0x7d00 : 0x7e00;
			byte[] pallettes;
			pallettes = new byte[fileData.length - palletteOffset];
			System.arraycopy(fileData, palletteOffset, pallettes, 0, pallettes.length);
			for (int y=0; y<200; y++) {
				byte[] lineData = new byte[160];
				System.arraycopy(fileData, base, lineData, 0, lineData.length);
				processSuperHiresLine(lineData, image, y, 
					fileData[0x7d00+y] /* N/A for 3200 mode */, pallettes);
				base+= lineData.length;
			}
		} else {
			for (int y=0; y<192; y++) {
				int base = (			// odd notation - bit value shifted right * hex value
					((y & 0x7) << 10)			// 00000111 * 0x0400
					| (y & 0x8) << 4			// 00001000 * 0x0080
					| (y & 0x30) << 4			// 00110000 * 0x0100
					| ((y & 0xc0) >> 6) * 0x028	// 11000000 * 0x0028
					) & 0x1fff;
				byte[] lineData = new byte[40];
				System.arraycopy(fileData, base, lineData, 0, 40);
				if (isHiresBlackAndWhiteMode()) {
					processHiresBlackAndWhiteLine(lineData, image, y);
				} else if (isHiresColorMode()) {
					processHiresColorLine(lineData, image, y);
				} else if (isDoubleHiresMode()) {
					byte[] lineData2 = new byte[40];
					System.arraycopy(fileData, base + 0x2000, lineData2, 0, 40);
					if (isDoubleHiresBlackAndWhiteMode()) {
						processDoubleHiresBlackAndWhiteLine(lineData, lineData2, image, y);
					} else if (isDoubleHiresColorMode()) {
						processDoubleHiresColorLine(lineData, lineData2, image, y);
					}
				} else {
					// oops...
				}
			}
		}
		try {
			image.setFileExtension(referenceImage.getFileExtension());
			ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
			image.save(outputStream);
			return outputStream.toByteArray();
		} catch (IOException ex) {
			return null;
		}
	}

	/**
	 * Given a specific line in the image, process it in hires black and white
	 * mode.
	 */
	protected void processHiresBlackAndWhiteLine(byte[] lineData, AppleImage image, int y) {
		for (int x=0; x<280; x++) {
			int offset = x / 7;	// byte across row
			int bit = x % 7;		// bit to test
			byte byt = lineData[offset];
			if (AppleUtil.isBitSet(byt, bit)) {
				image.setPoint(x, y, 0xffffff);
			} else {
				image.setPoint(x, y, 0x0);
			}
		}
	}

	/**
	 * Given a specific line in the image, process it in hires color mode.
	 * HGR color is two bits to determine color - essentially resolution is
	 * 140 horizontally, but it indicates the color for two pixels.
	 * <p>
	 * The names of pixels is a bit confusion - pixel0 is really the left-most
	 * pixel (not the low-value bit).
	 * To alleviate my bad naming, here is a color table to assist:<br>
	 * <pre>
	 * Color   Bits      RGB
	 * ======= ==== ========
	 * Black1   000 0x000000
	 * Green    001 0x00ff00
	 * Violet   010 0xff00ff
	 * White1   011 0xffffff
	 * Black2   100 0x000000
	 * Orange   101 0xff8000
	 * Blue     110 0x0000ff
	 * White2   111 0xffffff
	 * </pre>
	 * Remember: bits are listed as "highbit", "pixel0", "pixel1"!
	 */
	protected void processHiresColorLine(byte[] lineData, AppleImage image, int y) {
		for (int x=0; x<140; x++) {
			int x0 = x*2;
			int x1 = x0+1;
			int offset0 = x0 / 7;	// byte across row
			int bit0 = x0 % 7;		// bit to test
			boolean pixel0 = AppleUtil.isBitSet(lineData[offset0], bit0);
			int offset1 = x1 / 7;	// byte across row
			int bit1 = x1 % 7;		// bit to test
			boolean pixel1 = AppleUtil.isBitSet(lineData[offset1], bit1);
			int color;
			if (pixel0 && pixel1) {
				color = 0xffffff;	// white
			} else if (!pixel0 && !pixel1) {
				color = 0;			// black
			} else {
				boolean highbit = pixel0 ? AppleUtil.isBitSet(lineData[offset0], 7) :
					AppleUtil.isBitSet(lineData[offset1], 7);
				if (pixel0 && highbit) {
					color = 0x0000ff;	// blue
				} else if (pixel0 && !highbit) {
					color = 0xff00ff;	// violet
				} else if (pixel1 && !highbit) {
					color = 0x00ff00;	// green
				} else {	// pixel1 && highbit
					color = 0xff8000;	// orange
				}
			}
			if (pixel0) image.setPoint(x0, y, color);
			if (pixel1) image.setPoint(x1, y, color);
		}
	}

	/**
	 * Given a specific line in the image, process it in double hires black and white
	 * mode.
	 */
	protected void processDoubleHiresBlackAndWhiteLine(byte[] lineData1, byte[] lineData2, 
		AppleImage image, int y) {
			
		for (int x=0; x<560; x++) {
				// alternate bytes - switching memory banks
			byte[] lineData = (x % 14 < 7) ? lineData1 : lineData2;
			int rowOffset = x / 14;	// byte across row
			int bit = x % 7;			// bit to test
			byte byt = lineData[rowOffset];
			if (AppleUtil.isBitSet(byt, bit)) {
				image.setPoint(x, y*2, 0xffffff);
				image.setPoint(x, y*2+1, 0xffffff);
			} else {
				image.setPoint(x, y*2, 0x0);
				image.setPoint(x, y*2+1, 0x0);
			}
		}
	}

	/**
	 * Given a specific line in the image, process it in double hires color
	 * mode.  Treat image as 140x192 mode.
	 * <p>
	 * From the <a href='http://web.pdx.edu/~heiss/technotes/aiie/tn.aiie.03.html'>Apple2 
	 * technical note:
	 * <pre>
	 *                                          Repeated<br>
     *                                          Binary<br>
     *    Color         aux1  main1 aux2  main2 Pattern<br>
     *    Black          00    00    00    00    0000<br>
     *    Magenta        08    11    22    44    0001<br>
     *    Brown          44    08    11    22    0010<br>
     *    Orange         4C    19    33    66    0011<br>
     *    Dark Green     22    44    08    11    0100<br>
     *    Grey1          2A    55    2A    55    0101<br>
     *    Green          66    4C    19    33    0110<br>
     *    Yellow         6E    5D    3B    77    0111<br>
     *    Dark Blue      11    22    44    08    1000<br>
     *    Violet         19    33    66    4C    1001<br>
     *    Grey2          55    2A    55    2A    1010<br>
     *    Pink           5D    3B    77    6E    1011<br>
     *    Medium Blue    33    66    4C    19    1100<br>
     *    Light Blue     3B    77    6E    5D    1101<br>
     *    Aqua           77    6E    5D    3B    1110<br>
     *    White          7F    7F    7F    7F    1111
     * </pre>
	 */
	protected void processDoubleHiresColorLine(byte[] lineData1, byte[] lineData2, 
		AppleImage image, int y) {
		
		int[] bitValues = { 8,4,2,1 };
		int[] colorValues = APPLE_II_COLORS;
		for (int x=0; x<560; x+=4) {
			int colorValue = 0;
			for (int b = 0; b < 4; b++) {
				int xb = x+b;
				// alternate bytes - switching memory banks
				byte[] lineData = (xb % 14 < 7) ? lineData1 : lineData2;
				int rowOffset = xb / 14;	// byte across row
				int bit = xb % 7;			// bit to test
				byte byt = lineData[rowOffset];
				if (AppleUtil.isBitSet(byt, bit)) {
					colorValue+= bitValues[b];
				}
			}
			for (int b = 0; b < 4; b++) {
				image.setPoint(x+b, y*2, colorValues[colorValue]);
				image.setPoint(x+b, y*2+1, colorValues[colorValue]);
			}
		}
	}

	/**
	 * Given a specific line in the image, process it in super hires color
	 * mode.
	 * <p>
	 * The color map varies depending upon the SCB value(s) and the pallettes
	 * stored with the image. The SCB does not apple to 3200 SHR mode!
     * </pre>
	 */
	protected void processSuperHiresLine(byte[] lineData,
		AppleImage image, int y, byte scb, byte[] pallettes) {

		if (usesLinePalettes()) {
			int numPallettes = pallettes.length / 32;
			// 320 mode, no fill mode, and the palette entries are stored in reverse
			drawSuperHiresLine(lineData, image, y, 0, pallettes, (y % numPallettes) * 0x20, true);
		} else {
			drawSuperHiresLine(lineData, image, y, scb, pallettes, (scb & 0x0f) * 0x20, false);
		}
	}

	/**
	 * Draw one super hires line of any width.  A 320 mode pixel is drawn 2x2 and a
	 * 640 mode pixel 1x2, so every line is 4 image pixels per byte wide and the
	 * line lands on image rows y*2 and y*2+1.
	 * @param lineData the unpacked pixel bytes of the line
	 * @param y the line number
	 * @param scb the scan line control byte (only the fill mode and 640 mode bits are used)
	 * @param pallettes the bytes holding the palette
	 * @param palletteOffset where the line's 16 color palette (32 bytes) starts
	 * @param reversed true when the palette entries are stored 15 down to 0 (3200 color pictures)
	 */
	protected void drawSuperHiresLine(byte[] lineData, AppleImage image, int y, int scb,
		byte[] pallettes, int palletteOffset, boolean reversed) {

		boolean fillMode = (scb & 0x20) != 0;
		boolean mode320 = (scb & 0x80) == 0;
		// A line is as wide as its bytes, but no wider than the image (an odd pixel count).
		int width = Math.min(mode320 ? lineData.length * 2 : lineData.length * 4,
				mode320 ? image.getWidth() / 2 : image.getWidth());
		int yPosition = y*2;
		int lastColorValue = 0;

		for (int x=0; x<width; x++) {
			int colorNumber;
			if (mode320) {
				int offset = (x / 2);
				int colorBits = (x % 2);
				byte byt = lineData[offset];
				if (colorBits == 1) {
					colorNumber = (byt & 0x0f);
				} else {
					colorNumber = (byt & 0xf0) >> 4;
				}
				if (reversed) {
					colorNumber= 0x0f - colorNumber;	// pallette entries are reversed
				}
			} else {
				int offset = (x / 4);
				int colorBits = (x % 4);
				byte byt = lineData[offset];
				switch (colorBits) {
					case 0:	colorNumber = (byt & 0xc0) >> 6;
								break;
					case 1:	colorNumber = (byt & 0x30) >> 4;
								break;
					case 2:	colorNumber = (byt & 0x0c) >> 2;
								break;
					default:
					case 3:	colorNumber = (byt & 0x03);
								break;
				}
				// In 640 mode the four pixels of a byte use different quarters of the palette:
				// bits 7-6 colors 8-11, bits 5-4 colors 12-15, bits 3-2 colors 0-3 and
				// bits 1-0 colors 4-7 (Apple IIgs Hardware Reference, Super Hi-Res 640 mode).
				colorNumber += PALETTE_640_OFFSETS[colorBits];
			}
	
			int colorValue;		
			if (colorNumber == 0 && fillMode && mode320) {	// fill mode is a 320 mode feature
				colorValue = lastColorValue;
			} else {
				int colorWord = AppleUtil.getWordValue(pallettes,
					palletteOffset + colorNumber * 0x02);
				colorValue = 
					(colorWord & 0x0f00) << 12
					| (colorWord & 0x00f0) << 8
					| (colorWord & 0x000f) << 4;
				lastColorValue = colorValue;	// fill mode repeats the last color drawn
			}

			int xPosition = mode320 ? x*2 : x;
			image.setPoint(xPosition, yPosition, colorValue);
			image.setPoint(xPosition, yPosition+1, colorValue);
			if (mode320) {
				image.setPoint(xPosition+1, yPosition, colorValue);
				image.setPoint(xPosition+1, yPosition+1, colorValue);
			}
		}
	}
	
	/**
	 * Build a Paintworks packed picture (ProDOS $C0/$0000).  The file starts with a
	 * 16 color palette ($00-$1F), the background color ($20-$21) and 16 patterns
	 * ($22-$221).  The rest is PackBytes data holding 320 mode lines of 160 bytes,
	 * usually the full 396 line Paintworks page, which is drawn at its full height.
	 */
	protected AppleImage buildPaintworksImage(byte[] fileData) {
		if (fileData.length <= PAINTWORKS_HEADER_SIZE) {
			throw new IllegalArgumentException("Paintworks picture has no pixel data"); //$NON-NLS-1$
		}
		byte[] pixels = AppleUtil.unpackBytes(
				Arrays.copyOfRange(fileData, PAINTWORKS_HEADER_SIZE, fileData.length));
		int lines = Math.min(pixels.length / 160, PAINTWORKS_MAX_LINES);
		if (lines == 0) {
			throw new IllegalArgumentException("Paintworks picture holds less than one line"); //$NON-NLS-1$
		}
		AppleImage image = AppleImage.create(640, lines * 2);
		for (int y=0; y<lines; y++) {
			byte[] lineData = Arrays.copyOfRange(pixels, y * 160, (y + 1) * 160);
			drawSuperHiresLine(lineData, image, y, 0, fileData, 0, false);
		}
		return image;
	}

	/**
	 * Build an Apple Preferred Format picture (ProDOS $C0/$0002).  The file is a
	 * series of blocks, each a 4 byte length (that includes the header), a Pascal
	 * string name, and the block data.  Two blocks are used:
	 * <ul>
	 * <li>MAIN: master mode, pixels per scan line, number of color tables, the color
	 *     tables (32 bytes each), number of scan lines, a scan line directory (packed
	 *     byte count and mode word for each line), then each line packed with PackBytes.
	 *     The low byte of a line's mode word is its scan line control byte (palette,
	 *     fill mode, 640 mode).</li>
	 * <li>MULTIPAL (optional): number of palettes and a palette for each line, which
	 *     replaces the line's color table (3200 color pictures).</li>
	 * </ul>
	 * Other blocks are ignored.  Lines may be any width up to 1280 pixels (640 mode)
	 * and there may be up to 1024 of them.  Like the other super hires pictures, a
	 * 320 mode pixel is drawn 2x2 and a 640 mode pixel 1x2, so the image is the pixel
	 * count wide (doubled in 320 mode) and 2 pixels per line high; the pad pixels of a
	 * line with an odd pixel count are not drawn.
	 */
	protected AppleImage buildApplePreferredImage(byte[] fileData) {
		byte[] main = null;
		byte[] multiPalette = null;
		int offset = 0;
		while (offset + 5 <= fileData.length) {
			long length = (AppleUtil.getWordValue(fileData, offset)
					| ((long) AppleUtil.getWordValue(fileData, offset + 2) << 16));
			int nameLength = AppleUtil.getUnsignedByte(fileData[offset + 4]);
			if (length < 5 + nameLength || length > fileData.length - offset) {
				break;	// not a block; stop reading
			}
			String name = new String(fileData, offset + 5, nameLength, StandardCharsets.US_ASCII);
			byte[] data = Arrays.copyOfRange(fileData, offset + 5 + nameLength, offset + (int) length);
			if ("MAIN".equals(name) && main == null) { //$NON-NLS-1$
				main = data;
			} else if ("MULTIPAL".equals(name) && multiPalette == null) { //$NON-NLS-1$
				multiPalette = data;
			}
			offset += (int) length;
		}
		if (main == null) {
			throw new IllegalArgumentException("Apple Preferred Format picture has no MAIN block"); //$NON-NLS-1$
		}
		int masterMode = AppleUtil.getWordValue(main, 0);
		int pixelsPerLine = AppleUtil.getWordValue(main, 2);
		int numColorTables = AppleUtil.getWordValue(main, 4);
		if (numColorTables < 1 || numColorTables > 16) {
			throw new IllegalArgumentException("Apple Preferred Format picture has " //$NON-NLS-1$
					+ numColorTables + " color tables"); //$NON-NLS-1$
		}
		int colorTableOffset = 6;
		int position = colorTableOffset + numColorTables * 32;
		int numLines = AppleUtil.getWordValue(main, position);
		position += 2;
		int directoryOffset = position;
		position += numLines * 4;
		int bytesPerLine = (masterMode & 0x80) != 0 ? (pixelsPerLine + 3) / 4 : (pixelsPerLine + 1) / 2;
		if (bytesPerLine < 1 || bytesPerLine > APF_MAX_BYTES_PER_LINE
				|| numLines < 1 || numLines > APF_MAX_LINES) {
			throw new IllegalArgumentException("Apple Preferred Format picture size is not supported"); //$NON-NLS-1$
		}
		int numPalettes = multiPalette == null ? 0 : AppleUtil.getWordValue(multiPalette, 0);
		int imageWidth = (masterMode & 0x80) != 0 ? pixelsPerLine : pixelsPerLine * 2;
		AppleImage image = AppleImage.create(imageWidth, numLines * 2);
		for (int y=0; y<numLines; y++) {
			int packedLength = AppleUtil.getWordValue(main, directoryOffset + y * 4);
			int lineMode = AppleUtil.getWordValue(main, directoryOffset + y * 4 + 2) & 0xff;
			byte[] packed = Arrays.copyOfRange(main, position, position + packedLength);
			position += packedLength;
			byte[] lineData = Arrays.copyOf(AppleUtil.unpackBytes(packed), bytesPerLine);
			if (y < numPalettes && multiPalette.length >= 2 + (y + 1) * 32) {
				drawSuperHiresLine(lineData, image, y, lineMode, multiPalette, 2 + y * 32, false);
			} else {
				int table = (lineMode & 0x0f) < numColorTables ? (lineMode & 0x0f) : 0;
				drawSuperHiresLine(lineData, image, y, lineMode, main, colorTableOffset + table * 32, false);
			}
		}
		return image;
	}

	/** Lo-res screen (40x48, 16 colors): a 1K text page 1 image, usually saved from $0400. */
	public static final int MODE_LORES = 11;
	/** Double lo-res screen (80x48, 16 colors): the auxiliary 1K page followed by the main 1K page. */
	public static final int MODE_DOUBLE_LORES = 12;
	/** Print Shop graphic, one color: 88x52 pixels in 572 bytes. */
	public static final int MODE_PRINT_SHOP = 13;
	/** Print Shop GS color graphic: three 572 byte planes (yellow, magenta, cyan). */
	public static final int MODE_PRINT_SHOP_COLOR = 14;
	/**
	 * Print Shop GS pattern, border, pixel shapes, full panel or letterhead; the auxiliary
	 * type says which (see {@link #setPrintShopPart(int)}).
	 */
	public static final int MODE_PRINT_SHOP_PART = 15;

	/**
	 * The bytes of a lo-res page that hold pixels: the last of the 24 rows ends at
	 * offset 1015 (the remaining 8 bytes are a "screen hole").
	 */
	public static final int LORES_PAGE_MINIMUM = 1016;
	/** Size of one lo-res page. */
	public static final int LORES_PAGE_SIZE = 1024;
	/** Width of a Print Shop graphic in pixels. */
	public static final int PRINT_SHOP_WIDTH = 88;
	/** Height of a Print Shop graphic in pixels. */
	public static final int PRINT_SHOP_HEIGHT = 52;
	/** Size of one Print Shop graphic plane: 11 bytes a row, 52 rows. */
	public static final int PRINT_SHOP_PLANE_SIZE = 572;

	/**
	 * The 16 Apple II colors, in double hires bit pattern order (see
	 * {@link #processDoubleHiresColorLine}).
	 */
	private static final int[] APPLE_II_COLORS = {
			0x000000, 0xff0000, 0x800000, 0xff8000,	// black, magenta, brown, orange
			0x008000, 0x808080, 0x00ff00, 0xffff00,	// dark green, gray1, green, yellow
			0x000080, 0xff00ff, 0x808080, 0xff80c0,	// dark blue, violet, gray2, pink
			0x0000a0, 0x0000ff, 0x00c080, 0xffffff	// medium blue, light blue, aqua, white
	};
	/**
	 * Lo-res color number to its double hires pattern (the same color): lo-res numbers
	 * 0-15 are black, magenta, dark blue, purple, dark green, gray1, medium blue, light
	 * blue, brown, orange, gray2, pink, green, yellow, aqua and white.  The two
	 * numberings differ by swapping bits 1 and 3.
	 */
	private static final int[] LORES_TO_DOUBLE_HIRES = { 0, 1, 8, 9, 4, 5, 12, 13, 2, 3, 10, 11, 6, 7, 14, 15 };
	/**
	 * Print Shop GS inks, indexed yellow*4 + magenta*2 + cyan: white (no ink), blue, red,
	 * purple, yellow, green, orange and black (all three inks).
	 */
	private static final int[] PRINT_SHOP_COLORS = {
			0xffffff, 0x0000ff, 0xff0000, 0xcc00cc, 0xffff00, 0x00ff00, 0xff6600, 0x000000
	};
	/** The Print Shop GS auxiliary type, in {@link #MODE_PRINT_SHOP_PART}. */
	private int printShopAuxType;

	/**
	 * Suggest a mode for an 8-bit binary file from its load address and length, or
	 * return 0 when it does not look like a lo-res screen or a Print Shop graphic.
	 * Both the address and the length must match, so other binaries of the same
	 * length stay with the binary filter:
	 * <ul>
	 * <li>lo-res: loaded at $0400 (text page 1), 1016 to 1024 bytes (the last 8
	 *     bytes of the page are a screen hole and are often left out);</li>
	 * <li>double lo-res: loaded at $0400, 2040 to 2048 bytes (two pages);</li>
	 * <li>Print Shop one color graphic: loaded at $5800, exactly 572 bytes, the
	 *     address Print Shop graphics are conventionally saved from.</li>
	 * </ul>
	 * @param address the load address (DOS 3.3 binary header, ProDOS BIN auxiliary type)
	 * @param length the file length in bytes
	 */
	public static int suggestEightBitMode(int address, int length) {
		if (address == 0x0400 && length >= LORES_PAGE_MINIMUM && length <= LORES_PAGE_SIZE) {
			return MODE_LORES;
		} else if (address == 0x0400 && length >= LORES_PAGE_SIZE + LORES_PAGE_MINIMUM
				&& length <= 2 * LORES_PAGE_SIZE) {
			return MODE_DOUBLE_LORES;
		} else if (address == 0x5800 && length == PRINT_SHOP_PLANE_SIZE) {
			return MODE_PRINT_SHOP;
		}
		return 0;
	}

	/**
	 * Build a lo-res (40x48) or double lo-res (80x48) screen.
	 * <p>
	 * A lo-res page is the 1K text page 1 ($0400-$07FF).  Text row r (0-23) starts at
	 * offset (r &amp; 7) * $80 + (r / 8) * $28, the same interleave as the text screen,
	 * and each of its 40 bytes holds two blocks: the low nibble is the upper block
	 * (line 2r) and the high nibble the lower block (line 2r+1).
	 * <p>
	 * A double lo-res file is 2K: the auxiliary memory page first, then the main
	 * memory page, the order this filter already uses for double hires (the first 8K
	 * of a 16K picture is auxiliary memory).  On screen the auxiliary byte is the left
	 * (even) column of each pair.  The hardware shows an auxiliary nibble shifted by
	 * one bit, so its lo-res color is the stored nibble rotated left by one bit (as
	 * emulators such as AppleWin draw it); a main memory nibble is the color itself.
	 * <p>
	 * Lo-res blocks are drawn 7 by 4 image pixels (a 280x192 image, like hires) and
	 * double lo-res blocks 7 by 8 (a 560x384 image, like double hires).
	 */
	protected AppleImage buildLoresImage(byte[] fileData, boolean doubleLores) {
		int required = doubleLores ? LORES_PAGE_SIZE + LORES_PAGE_MINIMUM : LORES_PAGE_MINIMUM;
		if (fileData.length < required) {
			throw new IllegalArgumentException("A lo-res screen needs " + required //$NON-NLS-1$
					+ " bytes; this file has " + fileData.length); //$NON-NLS-1$
		}
		int columns = doubleLores ? 80 : 40;
		int blockWidth = 7;
		int blockHeight = doubleLores ? 8 : 4;
		AppleImage image = AppleImage.create(columns * blockWidth, 48 * blockHeight);
		for (int row = 0; row < 24; row++) {
			int rowOffset = (row & 7) * 0x80 + (row >> 3) * 0x28;
			for (int column = 0; column < columns; column++) {
				int value;
				boolean auxiliary = doubleLores && (column % 2 == 0);
				if (doubleLores) {
					int page = auxiliary ? 0 : LORES_PAGE_SIZE;
					value = AppleUtil.getUnsignedByte(fileData[page + rowOffset + column / 2]);
				} else {
					value = AppleUtil.getUnsignedByte(fileData[rowOffset + column]);
				}
				int upper = value & 0x0f;
				int lower = value >> 4;
				if (auxiliary) {
					upper = rotateNibbleLeft(upper);
					lower = rotateNibbleLeft(lower);
				}
				fillBlock(image, column * blockWidth, row * 2 * blockHeight, blockWidth, blockHeight,
						APPLE_II_COLORS[LORES_TO_DOUBLE_HIRES[upper]]);
				fillBlock(image, column * blockWidth, (row * 2 + 1) * blockHeight, blockWidth, blockHeight,
						APPLE_II_COLORS[LORES_TO_DOUBLE_HIRES[lower]]);
			}
		}
		return image;
	}

	/** Rotate a 4 bit value left by one bit. */
	private static int rotateNibbleLeft(int nibble) {
		return ((nibble << 1) & 0x0e) | (nibble >> 3);
	}

	/** Fill a rectangle of the image with one color. */
	private static void fillBlock(AppleImage image, int left, int top, int width, int height, int color) {
		for (int y = top; y < top + height; y++) {
			for (int x = left; x < left + width; x++) {
				image.setPoint(x, y, color);
			}
		}
	}

	/**
	 * Build a Print Shop graphic: 88x52 pixels, 11 bytes a row, the leftmost pixel in
	 * the high bit of a byte.  A one color graphic (572 bytes) prints a set bit as
	 * black ink on white paper.  A Print Shop GS color graphic (1716 bytes) is three
	 * such planes in turn, yellow, magenta and cyan, mixed like ribbon inks.
	 * <p>
	 * Print Shop prints a graphic twice as wide and three times as tall as it is
	 * stored, so each pixel is drawn 2 by 3 image pixels (a 176x156 image).
	 * <p>
	 * There is no Apple File Type Note for Print Shop graphics. The size, the bit order,
	 * the plane order and the eight ink colors agree with the description in CiderPress
	 * II's Print Shop notes (FileConv/Gfx/PrintShop-notes.md).
	 * The 8-bit Print Shop stores its one color graphics in the same 572 byte layout.
	 */
	protected AppleImage buildPrintShopImage(byte[] fileData, boolean color) {
		int planes = color ? 3 : 1;
		if (fileData.length < planes * PRINT_SHOP_PLANE_SIZE) {
			throw new IllegalArgumentException("A Print Shop graphic needs " //$NON-NLS-1$
					+ planes * PRINT_SHOP_PLANE_SIZE + " bytes; this file has " + fileData.length); //$NON-NLS-1$
		}
		int bytesPerRow = PRINT_SHOP_WIDTH / 8;
		AppleImage image = AppleImage.create(PRINT_SHOP_WIDTH * 2, PRINT_SHOP_HEIGHT * 3);
		for (int y = 0; y < PRINT_SHOP_HEIGHT; y++) {
			for (int x = 0; x < PRINT_SHOP_WIDTH; x++) {
				int at = y * bytesPerRow + x / 8;
				int mask = 0x80 >> (x % 8);
				int rgb;
				if (color) {
					int ink = ((fileData[at] & mask) != 0 ? 4 : 0)
							| ((fileData[PRINT_SHOP_PLANE_SIZE + at] & mask) != 0 ? 2 : 0)
							| ((fileData[2 * PRINT_SHOP_PLANE_SIZE + at] & mask) != 0 ? 1 : 0);
					rgb = PRINT_SHOP_COLORS[ink];
				} else {
					rgb = (fileData[at] & mask) != 0 ? 0x000000 : 0xffffff;
				}
				fillBlock(image, x * 2, y * 3, 2, 3, rgb);
			}
		}
		return image;
	}

	/** One bitmap of a Print Shop GS part: bytes a row, pixels a row used, rows. */
	private record PrintShopTile(int bytesPerRow, int width, int rows) {
		int size() { return bytesPerRow * rows; }
	}

	/**
	 * Build a Print Shop GS pattern, border, pixel shapes, full panel or letterhead.
	 * Each is one or more bitmaps, the leftmost pixel in the high bit of a byte; in color
	 * each bitmap is three planes in turn (yellow, magenta, cyan, mixed as in
	 * {@link #buildPrintShopImage}). The layouts were read from the Print Shop GS disks:
	 * <ul>
	 * <li>pattern ($C311, color $C321): one 30x18 tile, 4 bytes a row (72 bytes a plane);</li>
	 * <li>border ($C312, color $C322): a 4-byte header, then a corner, a top side and a left
	 *     side, each 23x14, 3 bytes a row (130 or 382 bytes);</li>
	 * <li>pixel shapes ($C317, color $C327): a 14x14 shape, 2 bytes a row, then a 21x8
	 *     shape, 3 bytes a row (52 or 156 bytes);</li>
	 * <li>one color full panel ($C314): 440x364, 55 bytes a row, and one color letterhead
	 *     ($C315): 480x192, 60 bytes a row, both packed with PackBits.</li>
	 * </ul>
	 * Tiles and shapes are drawn side by side, each pixel 2 by 3 like the graphics; a full
	 * panel or letterhead is already in printed proportions and is drawn 1 by 1. Color full
	 * panels and letterheads are drawn by {@link #buildPrintShopColorPanelImage}.
	 */
	protected AppleImage buildPrintShopPartImage(byte[] fileData, int auxType) {
		if (auxType == 0xc316) {
			return buildPrintShopFontImage(fileData);
		}
		if (auxType == 0xc324 || auxType == 0xc325) {
			return auxType == 0xc324 ? buildPrintShopColorPanelImage(fileData, 440, 364)
					: buildPrintShopColorPanelImage(fileData, 480, 192);
		}
		boolean color = (auxType & 0x00f0) == 0x0020;
		int header = 0;
		int pixelWidth = 2, pixelHeight = 3;
		byte[] data = fileData;
		List<PrintShopTile> tiles;
		switch (auxType & 0x000f) {
		case 1:
			tiles = List.of(new PrintShopTile(4, 30, 18));
			break;
		case 2:
			header = 4;
			PrintShopTile side = new PrintShopTile(3, 23, 14);
			tiles = List.of(side, side, side);
			break;
		case 7:
			tiles = List.of(new PrintShopTile(2, 14, 14), new PrintShopTile(3, 21, 8));
			break;
		case 4:
		case 5:
			PrintShopTile panel = (auxType & 0x000f) == 4 ? new PrintShopTile(55, 440, 364)
					: new PrintShopTile(60, 480, 192);
			data = unpackBits(fileData, panel.size());
			tiles = List.of(panel);
			pixelWidth = 1;
			pixelHeight = 1;
			break;
		default:
			throw new IllegalArgumentException(String.format("Not a Print Shop GS part: $%04X", auxType)); //$NON-NLS-1$
		}
		int planes = color ? 3 : 1;
		int needed = header + planes * tiles.stream().mapToInt(PrintShopTile::size).sum();
		if (data.length < needed) {
			throw new IllegalArgumentException("This Print Shop GS part needs " + needed //$NON-NLS-1$
					+ " bytes; it has " + data.length); //$NON-NLS-1$
		}
		int gap = tiles.size() > 1 ? 2 : 0;
		int width = tiles.stream().mapToInt(t -> t.width() + gap).sum() - gap;
		int height = tiles.stream().mapToInt(PrintShopTile::rows).max().orElseThrow();
		AppleImage image = AppleImage.create(width * pixelWidth, height * pixelHeight);
		fillBlock(image, 0, 0, width * pixelWidth, height * pixelHeight, 0xffffff);
		int at = header;
		int left = 0;
		for (PrintShopTile tile : tiles) {
			for (int y = 0; y < tile.rows(); y++) {
				for (int x = 0; x < tile.width(); x++) {
					int offset = at + y * tile.bytesPerRow() + x / 8;
					int mask = 0x80 >> (x % 8);
					int rgb;
					if (color) {
						int ink = ((data[offset] & mask) != 0 ? 4 : 0)
								| ((data[offset + tile.size()] & mask) != 0 ? 2 : 0)
								| ((data[offset + 2 * tile.size()] & mask) != 0 ? 1 : 0);
						rgb = PRINT_SHOP_COLORS[ink];
					} else {
						rgb = (data[offset] & mask) != 0 ? 0x000000 : 0xffffff;
					}
					fillBlock(image, (left + x) * pixelWidth, y * pixelHeight, pixelWidth, pixelHeight, rgb);
				}
			}
			at += planes * tile.size();
			left += tile.width() + gap;
		}
		return image;
	}

	/**
	 * Build a Print Shop GS color full panel ($C324, 440x364) or letterhead ($C325, 480x192).
	 * The first byte says which inks the picture uses: bit k (1 to 7) for ink k, numbered as
	 * {@link #PRINT_SHOP_COLORS} are (yellow 4, magenta 2, cyan 1). A bitmap for each ink
	 * used follows, from ink 1 up, the leftmost pixel in the high bit of a byte; where
	 * bitmaps overlap their ink numbers are ORed. The bitmaps are packed as one stream by
	 * {@link #unpackPanel}. The layout agrees with every color panel and letterhead on the
	 * Print Shop GS disks (each unpacks to exactly its bitmaps) and with the description in
	 * Walter Tengler's MegaconvertGS (github.com/portwally/MegaconvertGS, PSPanel.s).
	 */
	protected AppleImage buildPrintShopColorPanelImage(byte[] fileData, int width, int height) {
		if (fileData.length < 2) {
			throw new IllegalArgumentException("A Print Shop GS color panel needs a byte of inks and its bitmaps"); //$NON-NLS-1$
		}
		int inkMask = fileData[0] & 0xfe;
		if (inkMask == 0) {
			throw new IllegalArgumentException("A Print Shop GS color panel uses one ink at least"); //$NON-NLS-1$
		}
		int bytesPerRow = width / 8;
		int planeSize = bytesPerRow * height;
		int[] inks = java.util.stream.IntStream.rangeClosed(1, 7).filter(k -> (inkMask >> k & 1) != 0).toArray();
		byte[] data = unpackPanel(fileData, 1, inks.length * planeSize);
		AppleImage image = AppleImage.create(width, height);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int offset = y * bytesPerRow + x / 8;
				int mask = 0x80 >> (x % 8);
				int ink = 0;
				for (int p = 0; p < inks.length; p++) {
					if ((data[p * planeSize + offset] & mask) != 0) {
						ink |= inks[p];
					}
				}
				image.setPoint(x, y, PRINT_SHOP_COLORS[ink]);
			}
		}
		return image;
	}

	/**
	 * Unpack a Print Shop GS color panel's bitmaps, starting at {@code from}, to exactly
	 * {@code size} bytes. A count byte n of 0-127 copies the next n+1 bytes and 129-255
	 * repeats the next byte 257-n times, as in PackBits; 128 is followed by a little-endian
	 * word count and a byte repeated that many times. Runs cross rows and bitmaps.
	 */
	static byte[] unpackPanel(byte[] packed, int from, int size) {
		byte[] out = new byte[size];
		int in = from, at = 0;
		while (in < packed.length && at < size) {
			int n = packed[in++] & 0xff;
			int count;
			if (n < 128) {
				count = Math.min(n + 1, Math.min(size - at, packed.length - in));
				System.arraycopy(packed, in, out, at, count);
				in += n + 1;
			} else {
				if (n == 128) {
					if (in + 2 >= packed.length) break;
					count = AppleUtil.getWordValue(packed, in);
					in += 2;
				} else {
					count = 257 - n;
				}
				if (in >= packed.length) break;
				count = Math.min(count, size - at);
				Arrays.fill(out, at, at + count, packed[in++]);
			}
			at += count;
		}
		if (at < size) {
			throw new IllegalArgumentException("Packed panel ends after " + at + " of " + size + " bytes"); //$NON-NLS-1$
		}
		return out;
	}

	/** Characters in a Print Shop GS font: $20 (space) to $7E. */
	private static final int PRINT_SHOP_FONT_CHARACTERS = 95;
	/** The tables of a Print Shop GS font end here; glyphs follow. */
	private static final int PRINT_SHOP_FONT_TABLES = 0x17e;

	/**
	 * Build a sheet of a Print Shop GS font ($F8/$C316): characters $21 to $7E in rows of 16.
	 * The layout was read from the fonts on the Print Shop GS disks: 95 widths (one byte per
	 * character from $20), a byte, 95 heights, a byte, then 95 little-endian offsets of the
	 * glyphs from the start of the file. A glyph is its height in rows of (width + 7) / 8
	 * bytes, the leftmost pixel in a byte's high bit, drawn from the top of the line (a
	 * descender makes a glyph taller). The space has no glyph. A glyph that lies outside the
	 * file, or inside the tables, means this is not such a font.
	 */
	protected AppleImage buildPrintShopFontImage(byte[] data) {
		int tables = PRINT_SHOP_FONT_TABLES;
		if (data.length < tables) {
			throw new IllegalArgumentException("A Print Shop GS font needs " + tables + " bytes of tables"); //$NON-NLS-1$
		}
		int cellWidth = 0, cellHeight = 0;
		for (int i = 1; i < PRINT_SHOP_FONT_CHARACTERS; i++) {
			int width = data[i] & 0xff;
			int height = data[96 + i] & 0xff;
			if (width == 0 || height == 0) continue;
			int offset = AppleUtil.getWordValue(data, 192 + 2 * i);
			if (offset < tables || offset + (width + 7) / 8 * height > data.length) {
				throw new IllegalArgumentException("Glyph " + i + " lies outside the font"); //$NON-NLS-1$
			}
			cellWidth = Math.max(cellWidth, width);
			cellHeight = Math.max(cellHeight, height);
		}
		if (cellWidth == 0) {
			throw new IllegalArgumentException("The font has no glyphs"); //$NON-NLS-1$
		}
		cellWidth += 2;
		cellHeight += 2;
		int columns = 16;
		int rows = (PRINT_SHOP_FONT_CHARACTERS - 1 + columns - 1) / columns;
		AppleImage image = AppleImage.create(columns * cellWidth, rows * cellHeight);
		fillBlock(image, 0, 0, columns * cellWidth, rows * cellHeight, 0xffffff);
		for (int i = 1; i < PRINT_SHOP_FONT_CHARACTERS; i++) {
			int width = data[i] & 0xff;
			int height = data[96 + i] & 0xff;
			if (width == 0 || height == 0) continue;
			int offset = AppleUtil.getWordValue(data, 192 + 2 * i);
			int bytesPerRow = (width + 7) / 8;
			int left = (i - 1) % columns * cellWidth + 1;
			int top = (i - 1) / columns * cellHeight + 1;
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					if ((data[offset + y * bytesPerRow + x / 8] & (0x80 >> (x % 8))) != 0) {
						image.setPoint(left + x, top + y, 0x000000);
					}
				}
			}
		}
		return image;
	}

	/**
	 * Unpack PackBits data (a count byte n: 0-127 copies the next n+1 bytes, 129-255 repeats
	 * the next byte 257-n times, 128 does nothing) to exactly {@code size} bytes.
	 */
	static byte[] unpackBits(byte[] packed, int size) {
		byte[] out = new byte[size];
		int in = 0, at = 0;
		while (in < packed.length && at < size) {
			int n = packed[in++] & 0xff;
			if (n < 128) {
				int count = Math.min(n + 1, size - at);
				System.arraycopy(packed, in, out, at, count);
				in += n + 1;
				at += count;
			} else if (n > 128) {
				int count = Math.min(257 - n, size - at);
				Arrays.fill(out, at, at + count, packed[in++]);
				at += count;
			}
		}
		if (at < size) {
			throw new IllegalArgumentException("Packed picture ends after " + at + " of " + size + " bytes"); //$NON-NLS-1$
		}
		return out;
	}

	/** Save an image in the reference image's format. */
	private static byte[] saveImage(AppleImage image) {
		try {
			image.setFileExtension(referenceImage.getFileExtension());
			ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
			image.save(outputStream);
			return outputStream.toByteArray();
		} catch (IOException ex) {
			return null;
		}
	}

	/**
	 * Indicates the data is a PackBytes stream that unpacks to exactly one 3200 color
	 * picture (38,400 bytes: 200 lines of pixels, then 200 palettes).
	 */
	public static boolean isPacked3200Picture(byte[] fileData) {
		try {
			return AppleUtil.unpackBytes(fileData).length == SHR_3200_SIZE;
		} catch (IndexOutOfBoundsException ex) {
			return false;
		}
	}

	/**
	 * Construct a series of icons based on the QuickDraw II Icon file format.
	 * In ProDOS, this is the ICN ($Ca) file format.
	 * <p>
	 * @see <a href="http://web.pdx.edu/~heiss/technotes/ftyp/ft.about.html">File Types</a>
	 */
	public AppleImage[] buildQuickDraw2Icons(FileEntry fileEntry) {
		List<AppleImage> icons = new ArrayList<>();
		int offset = 26;	// skip file header
		byte[] filedata = fileEntry.getFileData();
		while (offset < filedata.length) {
			int iDataLen = AppleUtil.getWordValue(filedata, offset);
			if (iDataLen == 0) break;	// end of file
			AppleImage[] imageAndMask = buildQuickDraw2IconAndMask(filedata, offset+86);
			icons.add(imageAndMask[0]);
			icons.add(imageAndMask[1]);
			offset+= iDataLen;
		}
		AppleImage[] images = new AppleImage[icons.size()];
		icons.toArray(images); 
		return images;
	}
	
	/**
	 * Each icon is composed of two images - one an icon and the other is the mask.
	 */
	protected AppleImage[] buildQuickDraw2IconAndMask(byte[] filedata, int offset) {
		boolean colorIcon = AppleUtil.getWordValue(filedata, offset) == 0x8000;
		//int iconSize = AppleUtil.getWordValue(filedata, offset+2);
		int iconHeight = AppleUtil.getWordValue(filedata, offset+4);
		int iconWidth = AppleUtil.getWordValue(filedata, offset+6);
		AppleImage[] iconAndMask = new AppleImage[2];
		offset+= 8;
		iconAndMask[0] = buildQuickDraw2IconOrMask(filedata, colorIcon, iconHeight, iconWidth, offset);
		int bytesWide = 1 + ((iconWidth - 1) / 2);
		offset+= bytesWide * iconHeight;
		iconAndMask[1] = buildQuickDraw2IconOrMask(filedata, false, iconHeight, iconWidth, offset);
		return iconAndMask;
	}
	
	/**
	 * Build an image of an individual icon or its mask. 
	 */
	protected AppleImage buildQuickDraw2IconOrMask(byte[] filedata, boolean isColor, int height, int width, int offset) {
		AppleImage icon = AppleImage.create(width, height);
		int[] colors = {	// this is a wild guess, by the way!
				0x000000, 0xff0000, 0x800000, 0xff8000,	// black, magenta, brown, orange
				0x008000, 0x808080, 0x00ff00, 0xffff00,	// dark green, grey1, green, yellow
				0x000080, 0xff00ff, 0x808080, 0xff80c0,	// dark blue, violet, grey2, pink
				0x0000a0, 0x0000ff, 0x00c080, 0xffffff	// medium blue, light blue, aqua, white
		};
		int[] grays = {	// a logical guess...
				0x000000, 0x111111, 0x222222, 0x333333,
				0x444444, 0x555555, 0x666666, 0x777777,
				0x888888, 0x999999, 0xaaaaaa, 0xbbbbbb,
				0xcccccc, 0xdddddd, 0xeeeeee, 0xffffff
		};
		for (int y=0; y<height; y++) {
			for (int x=0; x<width; x++) {
				if (x > 0 && x%2 == 0) {
					offset++;
				}
				int byteValue = AppleUtil.getUnsignedByte(filedata[offset]);
				int pixel = 0;
				if (x%2 == 0) {
					pixel = byteValue & 0x0f;
				} else {
					pixel = byteValue & 0xf0 >> 4;
				}
				int color = isColor ? colors[pixel] : grays[pixel];
				icon.setPoint(x, y, color);
			}
			offset++;
		}
		return icon;
	}

	/**
	 * Copy an image from the source image to the destination image.
	 * This isn't optimal, nor can it be - we're hiding the actual image
	 * implementation, after all.  Initially written to handle Apple IIGS
	 * Toolbox Icon files.
	 */
	public void copyImage(AppleImage destImage, AppleImage srcImage, int xStart, int yStart) {
		for (int y=0; y<srcImage.getHeight(); y++) {
			for (int x=0; x<srcImage.getWidth(); x++) {
				destImage.setPoint(xStart+x, yStart+y, srcImage.getPoint(x,y));
			}
		}
	}

	/**
	 * Give file extensions.
	 */
	public static String[] getFileExtensions() {
		return referenceImage.getAvailableExtensions();
	}

	/**
	 * Give suggested file name.
	 */
	public String getSuggestedFileName(FileEntry fileEntry) {
		String fileName = fileEntry.getFilename().trim();
		if (!fileName.toLowerCase().endsWith("." + getExtension())) { //$NON-NLS-1$
			fileName = fileName + "." + getExtension(); //$NON-NLS-1$
		}
		return fileName;
	}
	
	/**
	 * Set the format name.
	 */
	public void setExtension(String extension) {
		referenceImage.setFileExtension(extension);
	}
	
	/**
	 * Get the format name.
	 */
	public String getExtension() {
		return referenceImage.getFileExtension();
	}
	
	/**
	 * Set the color mode.
	 */
	public void setMode(int mode) {
		this.mode = mode;
	}

	/**
	 * Indicates if this is configured for hires black &amp; white mode.
	 */
	public boolean isHiresBlackAndWhiteMode() {
		return mode == MODE_HGR_BLACK_AND_WHITE;
	}
	
	/**
	 * Indicates if this is configured for hires color mode.
	 */
	public boolean isHiresColorMode() {
		return mode == MODE_HGR_COLOR;
	}
	
	/**
	 * Indicates if this is configured for double hires black &amp; white mode.
	 */
	public boolean isDoubleHiresBlackAndWhiteMode() {
		return mode == MODE_DHR_BLACK_AND_WHITE;
	}
	
	/**
	 * Indicates if this is configured for double hires color mode.
	 */
	public boolean isDoubleHiresColorMode() {
		return mode == MODE_DHR_COLOR;
	}
	
	/**
	 * Indicates if this is configured for super hires 16 color mode.
	 */
	public boolean isSuperHires16Mode() {
		return mode == MODE_SHR_16;
	}
	
	/**
	 * Indicates if this is configured for super hires 3200 color mode.
	 */
	public boolean isSuperHires3200Mode() {
		return mode == MODE_SHR_3200;
	}
	
	/**
	 * Indicates if this is a hires mode.
	 */
	public boolean isHiresMode() {
		return isHiresBlackAndWhiteMode() || isHiresColorMode();
	}
	
	/**
	 * Indicates if this is a double hires mode.
	 */
	public boolean isDoubleHiresMode() {
		return isDoubleHiresBlackAndWhiteMode() || isDoubleHiresColorMode();
	}
	
	/**
	 * Indicates if this is a super-hires mode.
	 */
	public boolean isSuperHiresMode() {
		return isSuperHires16Mode() || isSuperHires3200Mode();
	}
	
	/**
	 * Indicates if this is a QuickDraw II Icon.
	 */
	public boolean isQuickDraw2Icon() {
		return mode == MODE_QUICKDRAW2_ICON;
	}

	/**
	 * Indicates if this is configured for Paintworks packed pictures ($C0/$0000).
	 */
	public boolean isPaintworksMode() {
		return mode == MODE_SHR_PAINTWORKS;
	}

	/**
	 * Indicates if this is configured for Apple Preferred Format pictures ($C0/$0002).
	 */
	public boolean isApplePreferredMode() {
		return mode == MODE_SHR_APPLE_PREFERRED;
	}

	/**
	 * Indicates if this is configured for packed 3200 color pictures ($F1/$0004 or $C0/$0004).
	 */
	public boolean isSuperHires3200PackedMode() {
		return mode == MODE_SHR_3200_PACKED;
	}

	/**
	 * Indicates if this is configured for lo-res screens.
	 */
	public boolean isLoresMode() {
		return mode == MODE_LORES;
	}

	/**
	 * Indicates if this is configured for double lo-res screens.
	 */
	public boolean isDoubleLoresMode() {
		return mode == MODE_DOUBLE_LORES;
	}

	/**
	 * Indicates if this is configured for Print Shop graphics (one color or color).
	 */
	public boolean isPrintShopMode() {
		return mode == MODE_PRINT_SHOP || mode == MODE_PRINT_SHOP_COLOR;
	}

	/**
	 * Indicates if this is configured for a Print Shop GS pattern, border, pixel shapes,
	 * full panel or letterhead.
	 */
	public boolean isPrintShopPartMode() {
		return mode == MODE_PRINT_SHOP_PART;
	}

	/**
	 * True for the Print Shop GS ($F8) auxiliary types {@link #setPrintShopPart(int)} draws.
	 */
	public static boolean isPrintShopPart(int auxType) {
		switch (auxType) {
		case 0xc311: case 0xc321:	// pattern
		case 0xc312: case 0xc322:	// border
		case 0xc317: case 0xc327:	// pixel shapes
		case 0xc314: case 0xc315:	// one color full panel, letterhead
		case 0xc324: case 0xc325:	// color full panel, letterhead
		case 0xc316:				// font
			return true;
		default:
			return false;
		}
	}

	/** Draw a Print Shop GS part of the given auxiliary type; see {@link #isPrintShopPart(int)}. */
	public void setPrintShopPart(int auxType) {
		if (!isPrintShopPart(auxType)) {
			throw new IllegalArgumentException(String.format("Not a Print Shop GS part: $%04X", auxType)); //$NON-NLS-1$
		}
		this.mode = MODE_PRINT_SHOP_PART;
		this.printShopAuxType = auxType;
	}

	/**
	 * Indicates if this is configured for Print Shop GS color graphics.
	 */
	public boolean isPrintShopColorMode() {
		return mode == MODE_PRINT_SHOP_COLOR;
	}

	/**
	 * Indicates the picture has a (reversed) palette for every line: 3200 color mode,
	 * packed or not.
	 */
	private boolean usesLinePalettes() {
		return isSuperHires3200Mode() || isSuperHires3200PackedMode();
	}
}
