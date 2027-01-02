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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Shows an AppleWorks GS database (ProDOS type $52, auxiliary type $8010) as CSV: the field
 * names, then one line per record. Every value that is not empty is quoted: text as stored,
 * numbers as plain decimals (Inf, -Inf or NaN when not finite), dates as yyyy-MM-dd and times
 * as HH:mm:ss; a calculated field shows its saved value ("Error" for an error).
 * <p>
 * File layout (AppleWorks GS 1.1). All numbers are little-endian:
 * <ul>
 * <li>$11C, word: field count. $120, word: record count. $15E, dword: handle of the first field.</li>
 * <li>$1EE: the record list (a byte-count dword, record handles, $FFFFFFFF), then the display-order
 *     list (byte-count dword and bytes), then the saved heap.</li>
 * <li>The heap: a length dword and a control block starting "Heap" (word $0C: 4 x table
 *     segments; word $0E: 4 x data segments), then each data segment and then each handle-table
 *     segment (newest first), each with a length dword.</li>
 * <li>A handle's low word is an offset into a table segment, its high word 4 x that segment's
 *     number (from 1). The table entry's low word is the block's offset in a data segment, its
 *     high word 4 x that data segment's number. A block is a size word and that many bytes.</li>
 * <li>A field definition block: word 12 the type (0 text, 1 numeric, 2 date, 3 time,
 *     4 picture, 5 static text), handle 32 the label, handle 50 the next field, handle 58
 *     the name (or the report column heading, once one is set), handle 62 that heading.</li>
 * <li>A record block: four bytes, then one value handle per field (0 or $10000000 empty,
 *     $40000000 a calculated Error).</li>
 * </ul>
 * Apple published no layout for this file type. This layout was worked out from databases
 * saved by AppleWorks GS 1.1, changing one thing per save; fields not listed here are not
 * understood.
 */
public class AppleWorksGSDataBaseFileFilter implements FileFilter {
	private static final int FIELD_COUNT_OFFSET = 0x11C;
	private static final int RECORD_COUNT_OFFSET = 0x120;
	private static final int FIRST_FIELD_OFFSET = 0x15E;
	private static final int RECORD_LIST_OFFSET = 0x1EE;
	private static final int FIELD_TYPE = 12, FIELD_LABEL = 32, FIELD_NEXT = 50, FIELD_NAME = 58,
			FIELD_HEADING = 62, FIELD_BLOCK_BYTES = 0x66;
	private static final int TEXT = 0, NUMERIC = 1, DATE = 2, TIME = 3, PICTURE = 4;
	private static final long EMPTY_VALUE = 0x10000000L, ERROR_VALUE = 0x40000000L;
	private static final int MAXIMUM_FIELDS = 1024;

	@Override
	public byte[] filter(FileEntry fileEntry) {
		List<List<String>> table;
		try {
			table = read(fileEntry.getFileData());
		} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
			// Not a layout this reader knows: show the bytes instead.
			return new BinaryFileFilter().filter(fileEntry);
		}
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		PrintWriter out = new PrintWriter(bytes, false, StandardCharsets.UTF_8);
		for (List<String> row : table) {
			List<String> fields = new ArrayList<>();
			for (String value : row) {
				fields.add(value.isEmpty() ? "" : AppleWorksGSSpreadSheetFileFilter.quote(value));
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
	 * Reads the field names (first row) and the records of an AppleWorks GS database file.
	 * @throws IllegalArgumentException when the file does not have the expected layout
	 */
	static List<List<String>> read(byte[] file) {
		if (file.length < RECORD_LIST_OFFSET + 16) {
			throw new IllegalArgumentException("Too short to be an AppleWorks GS database.");
		}
		int fieldCount = word(file, FIELD_COUNT_OFFSET);
		int recordCount = word(file, RECORD_COUNT_OFFSET);
		int position = RECORD_LIST_OFFSET;
		int listBytes = length(file, position);
		position += 4;
		List<Long> recordHandles = new ArrayList<>();
		for (int offset = 0; offset + 4 <= listBytes; offset += 4) {
			long handle = dword(file, position + offset);
			if (handle == 0xFFFFFFFFL) break;
			recordHandles.add(handle);
		}
		if (recordHandles.size() != recordCount) {
			throw new IllegalArgumentException("The record list does not match the record count.");
		}
		position += listBytes;
		position += 4 + length(file, position);	// the display-order list
		Heap heap = new Heap(file, position);

		List<String> names = new ArrayList<>();
		List<Integer> types = new ArrayList<>();
		long fieldHandle = dword(file, FIRST_FIELD_OFFSET);
		while (fieldHandle != 0 && names.size() < fieldCount) {
			Block definition = heap.block(fieldHandle);
			if (definition.size() < FIELD_BLOCK_BYTES) {
				throw new IllegalArgumentException("A field definition block is too short.");
			}
			// Handle 58 holds the name until a report column heading replaces it; the label
			// (handle 32) keeps the name, so once a heading is set the name comes from the label.
			long nameHandle = definition.dword(FIELD_NAME);
			long labelHandle = definition.dword(FIELD_LABEL);
			boolean headingReplacedName = labelHandle != 0 && definition.dword(FIELD_HEADING) == nameHandle;
			names.add(pascal(heap.block(headingReplacedName ? labelHandle : nameHandle)));
			types.add(definition.word(FIELD_TYPE));
			fieldHandle = definition.dword(FIELD_NEXT);
			if (names.size() > MAXIMUM_FIELDS) {
				throw new IllegalArgumentException("The field list does not end.");
			}
		}
		if (names.size() != fieldCount) {
			throw new IllegalArgumentException("The field list does not match the field count.");
		}
		List<List<String>> table = new ArrayList<>();
		table.add(names);
		for (long recordHandle : recordHandles) {
			Block record = heap.block(recordHandle);
			if (record.size() < 4 + 4 * fieldCount) {
				throw new IllegalArgumentException("A record block is too short for its fields.");
			}
			List<String> values = new ArrayList<>();
			for (int field = 0; field < fieldCount; field++) {
				long value = record.dword(4 + 4 * field);
				if (value == ERROR_VALUE) {
					values.add("Error");
				} else if (value == 0 || value == EMPTY_VALUE) {
					values.add("");
				} else if (types.get(field) == PICTURE) {
					values.add("(picture)");
				} else {
					values.add(value(types.get(field), heap.block(value)));
				}
			}
			table.add(values);
		}
		return table;
	}

	/** A record value as text, by field type; a value without the expected shape is shown as hex. */
	static String value(int type, Block block) {
		switch (type) {
		case TEXT:
			return pascal(block);
		case NUMERIC:
			if (block.size() == 10) {
				double number = AppleWorksGSSpreadSheetFileFilter.extended(block.file, block.offset);
				if (Double.isNaN(number)) return "NaN";
				if (Double.isInfinite(number)) return number > 0 ? "Inf" : "-Inf";
				return AppleWorksGSSpreadSheetFileFilter.number(number);
			}
			break;
		case DATE:	// day - 1, month - 1, year - 1900, weekday
			if (block.size() == 4 && block.unsigned(1) < 12 && block.unsigned(0) < 31) {
				return String.format("%04d-%02d-%02d", 1900 + block.unsigned(2), block.unsigned(1) + 1, block.unsigned(0) + 1);
			}
			break;
		case TIME:	// second, minute, hour (1 to 24: 12 is midnight, 24 is noon), zero
			if (block.size() == 4 && block.unsigned(2) <= 24 && block.unsigned(1) < 60 && block.unsigned(0) < 60) {
				int hour = switch (block.unsigned(2)) { case 12 -> 0; case 24 -> 12; default -> block.unsigned(2); };
				return String.format("%02d:%02d:%02d", hour, block.unsigned(1), block.unsigned(0));
			}
			break;
		default:
			break;
		}
		return "hex:" + HexFormat.of().withUpperCase().formatHex(block.file, block.offset, block.offset + block.size);
	}

	private static String pascal(Block block) {
		if (block.size() == 0 || 1 + block.unsigned(0) > block.size()) {
			throw new IllegalArgumentException("A text block has a bad length.");
		}
		return AppleWorksGSSpreadSheetFileFilter.text(block.file, block.offset + 1, block.unsigned(0));
	}

	/** A heap block: where it is in the file and how long. */
	record Block(byte[] file, int offset, int size) {
		int unsigned(int index) { return file[offset + index] & 0xff; }
		int word(int index) { return AppleWorksGSSpreadSheetFileFilter.word(file, offset + index); }
		long dword(int index) { return AppleWorksGSSpreadSheetFileFilter.dword(file, offset + index); }
	}

	/** The saved heap: data segments and handle-table segments, each a length dword and bytes. */
	static class Heap {
		private final byte[] file;
		private final List<int[]> data = new ArrayList<>();		// offset, length in the file
		private final Map<Integer, int[]> tables = new HashMap<>();	// by table number (from 1)

		Heap(byte[] file, int position) {
			this.file = file;
			int controlBytes = length(file, position);
			position += 4;
			if (controlBytes < 0x18 || file[position] != 'H' || file[position + 1] != 'e'
					|| file[position + 2] != 'a' || file[position + 3] != 'p') {
				throw new IllegalArgumentException("No heap control block.");
			}
			int tableCount = word(file, position + 0x0C) / 4;
			int dataCount = word(file, position + 0x0E) / 4;
			if (tableCount < 1 || tableCount > 256 || dataCount < 1 || dataCount > 256) {
				throw new IllegalArgumentException("The heap counts are not valid.");
			}
			position += controlBytes;
			for (int i = 0; i < dataCount; i++) {
				int length = length(file, position);
				data.add(new int[] { position + 4, length });
				position += 4 + length;
			}
			for (int number = tableCount; number >= 1; number--) {	// newest (highest number) first
				int length = length(file, position);
				tables.put(number, new int[] { position + 4, length });
				position += 4 + length;
			}
		}

		Block block(long handle) {
			int slot = (int) (handle & 0xffff);
			int tableNumber = (int) (handle >>> 16);
			int[] table = (tableNumber & 3) == 0 ? tables.get(tableNumber / 4) : null;
			if (table == null || (slot & 3) != 0 || slot + 4 > table[1]) {
				throw new IllegalArgumentException(String.format("The handle $%08X is outside the handle tables.", handle));
			}
			int offset = AppleWorksGSSpreadSheetFileFilter.word(file, table[0] + slot);
			int dataNumber = AppleWorksGSSpreadSheetFileFilter.word(file, table[0] + slot + 2);
			if ((dataNumber & 3) != 0 || dataNumber == 0 || dataNumber / 4 > data.size()) {
				throw new IllegalArgumentException(String.format("The handle $%08X names no data segment.", handle));
			}
			int[] segment = data.get(dataNumber / 4 - 1);
			if (offset < 0x4A || offset + 2 > segment[1]) {
				throw new IllegalArgumentException(String.format("The handle $%08X points outside its data segment.", handle));
			}
			int size = AppleWorksGSSpreadSheetFileFilter.word(file, segment[0] + offset);
			if (offset + 2 + size > segment[1]) {
				throw new IllegalArgumentException("A heap block runs past its data segment.");
			}
			return new Block(file, segment[0] + offset + 2, size);
		}
	}

	private static int length(byte[] file, int position) {
		if (position + 4 > file.length) {
			throw new IllegalArgumentException("The file ends early.");
		}
		long length = dword(file, position);
		if (length > file.length - position - 4) {
			throw new IllegalArgumentException("A length runs past the end of the file.");
		}
		return (int) length;
	}
	private static int word(byte[] file, int offset) {
		return AppleWorksGSSpreadSheetFileFilter.word(file, offset);
	}
	private static long dword(byte[] file, int offset) {
		return AppleWorksGSSpreadSheetFileFilter.dword(file, offset);
	}
}
