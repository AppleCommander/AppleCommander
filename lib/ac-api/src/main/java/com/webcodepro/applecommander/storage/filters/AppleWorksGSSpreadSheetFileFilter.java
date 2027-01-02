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
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Shows an AppleWorks GS spreadsheet (ProDOS type $51, auxiliary type $8010) as CSV: one line
 * per row, labels quoted, numbers plain, and formula cells as the formula AppleWorks GS shows
 * (for example "=Sum(A1..A3)").
 * <p>
 * File layout (AppleWorks GS 1.1). All numbers are little-endian:
 * <ul>
 * <li>$11C, dword: bytes from $120 to the end of the file.</li>
 * <li>$166, word: length of a column-width table that follows (0 or 704).</li>
 * <li>Then a dword (zero), the last row and last column (words), and a dword with the length
 *     of the cell block, counted from that dword to the end of the file.</li>
 * <li>Cell records: row, column (from 1) and record length (words, the length counting these
 *     six bytes), then five attribute bytes and the value. Attribute byte 1 has $20 for a
 *     number and $40 for a formula. A number is a 10-byte SANE extended value; a label is a
 *     length byte and text; a formula with a text result has its text length in attribute
 *     byte 4 and the text unpadded. A formula's compiled form follows its value.</li>
 * <li>Four trailing bytes.</li>
 * </ul>
 * Apple published no layout for this file type. This layout was worked out from spreadsheets
 * saved by AppleWorks GS 1.1; fields not listed here are not understood.
 */
public class AppleWorksGSSpreadSheetFileFilter implements FileFilter {
	private static final int HEADER_BYTES = 0x120;
	private static final int BODY_LENGTH_OFFSET = 0x11C;
	private static final int WIDTH_COUNT_OFFSET = 0x166;
	private static final int TRAILER_BYTES = 4;
	private static final int NUMBER_FLAG = 0x20;
	private static final int FORMULA_FLAG = 0x40;
	private static final int EXTENDED_SIZE = 10;

	/** One cell as it is shown: a quoted label or formula, or a plain number. */
	record Cell(int row, int column, String csv) {}

	@Override
	public byte[] filter(FileEntry fileEntry) {
		byte[] data = fileEntry.getFileData();
		List<Cell> cells;
		try {
			cells = read(data);
		} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
			// Not a layout this reader knows: show the bytes instead.
			return new BinaryFileFilter().filter(fileEntry);
		}
		TreeMap<Integer, TreeMap<Integer, String>> rows = new TreeMap<>();
		for (Cell cell : cells) {
			rows.computeIfAbsent(cell.row(), r -> new TreeMap<>()).put(cell.column(), cell.csv());
		}
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		PrintWriter out = new PrintWriter(bytes, false, StandardCharsets.UTF_8);
		int lastRow = rows.isEmpty() ? 0 : rows.lastKey();
		for (int row = 1; row <= lastRow; row++) {
			TreeMap<Integer, String> line = rows.get(row);
			List<String> fields = new ArrayList<>();
			if (line != null) {
				for (int column = 1; column <= line.lastKey(); column++) {
					fields.add(line.getOrDefault(column, ""));
				}
			}
			out.print(String.join(",", fields));
			out.print('\n');
		}
		out.flush();
		return bytes.toByteArray();
	}

	@Override
	public String getSuggestedFileName(FileEntry fileEntry) {
		return fileEntry.getFilename() + ".csv"; //$NON-NLS-1$
	}

	/**
	 * Reads the cells of an AppleWorks GS spreadsheet file.
	 * @throws IllegalArgumentException when the file does not have the expected layout
	 */
	static List<Cell> read(byte[] file) {
		if (file.length < WIDTH_COUNT_OFFSET + 2 + 12 + TRAILER_BYTES) {
			throw new IllegalArgumentException("Too short to be an AppleWorks GS spreadsheet.");
		}
		if (dword(file, BODY_LENGTH_OFFSET) != file.length - HEADER_BYTES) {
			throw new IllegalArgumentException("The body length does not match the file length.");
		}
		int position = WIDTH_COUNT_OFFSET + 2 + word(file, WIDTH_COUNT_OFFSET);
		position += 8;	// a zero dword, then the last row and last column
		long blockLength = dword(file, position);
		if (blockLength < 4 + TRAILER_BYTES || position + blockLength != file.length) {
			throw new IllegalArgumentException("The cell block does not end at the end of the file.");
		}
		position += 4;
		int end = file.length - TRAILER_BYTES;
		List<Cell> cells = new ArrayList<>();
		while (position < end) {
			int row = word(file, position);
			int column = word(file, position + 2);
			int length = word(file, position + 4);
			if (row == 0 || column == 0 || length < 6 + 5 || position + length > end) {
				throw new IllegalArgumentException("A cell record is not valid.");
			}
			int data = position + 6;
			int dataEnd = position + length;
			int flags = file[data + 1] & 0xff;
			int value = data + 5;
			if ((flags & NUMBER_FLAG) != 0) {
				if ((file[data + 4] & 0xff) != EXTENDED_SIZE || value + EXTENDED_SIZE > dataEnd) {
					throw new IllegalArgumentException("A number cell does not hold a 10-byte number.");
				}
				if ((flags & FORMULA_FLAG) != 0) {
					cells.add(new Cell(row, column, quote("=" + AppleWorksGSFormula.decompile(
							file, value + EXTENDED_SIZE, dataEnd, row, column))));
				} else {
					cells.add(new Cell(row, column, number(extended(file, value))));
				}
			} else if ((flags & FORMULA_FLAG) != 0) {
				int textLength = file[data + 4] & 0xff;
				cells.add(new Cell(row, column, quote("=" + AppleWorksGSFormula.decompile(
						file, value + textLength, dataEnd, row, column))));
			} else {
				int textLength = file[value] & 0xff;
				if (value + 1 + textLength > dataEnd) {
					throw new IllegalArgumentException("A label is longer than its cell.");
				}
				cells.add(new Cell(row, column, quote(text(file, value + 1, textLength))));
			}
			position += length;
		}
		return cells;
	}

	/** A SANE extended (80-bit) number: 64-bit significand with explicit integer bit, then sign and exponent. */
	static double extended(byte[] data, int offset) {
		long significand = 0;
		for (int i = 7; i >= 0; i--) {
			significand = (significand << 8) | (data[offset + i] & 0xff);
		}
		int word = word(data, offset + 8);
		boolean negative = (word & 0x8000) != 0;
		int exponent = word & 0x7fff;
		if (exponent == 0x7fff) {
			return (significand << 1) == 0 ? (negative ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY) : Double.NaN;
		}
		if (significand == 0) {
			return negative ? -0.0 : 0.0;
		}
		// Normalize, keep the top 53 bits and round once (to nearest, ties to even) on the
		// 11 bits below them, so the value is not rounded twice.
		int shift = Long.numberOfLeadingZeros(significand);
		significand <<= shift;
		long mantissa = significand >>> 11;
		long rest = significand & 0x7ff;
		if (rest > 0x400 || (rest == 0x400 && (mantissa & 1) != 0)) {
			mantissa++;
		}
		double magnitude = Math.scalb((double) mantissa, exponent - 16383 - 52 - shift);
		return negative ? -magnitude : magnitude;
	}

	/** IIgs text uses the Macintosh character set above $7F. */
	static String text(byte[] data, int offset, int length) {
		return new String(data, offset, length, IIGS_CHARSET);
	}
	private static final Charset IIGS_CHARSET = Charset.isSupported("x-MacRoman")
			? Charset.forName("x-MacRoman") : StandardCharsets.ISO_8859_1;

	static String quote(String value) {
		return '"' + value.replace("\"", "\"\"") + '"'; //$NON-NLS-1$ //$NON-NLS-2$
	}
	static String number(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return ""; //$NON-NLS-1$
		}
		return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}
	static int word(byte[] data, int offset) {
		return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8;
	}
	static long dword(byte[] data, int offset) {
		return word(data, offset) | (long) word(data, offset + 2) << 16;
	}
}
