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

/**
 * Turns the compiled formula AppleWorks GS 1.1 stores beside a spreadsheet formula cell back
 * into the text AppleWorks GS shows (without the leading "=").
 * <p>
 * A compiled formula starts with two words: the offset of the token list and the offset of the
 * constant area, both from the start of the compiled formula. Cell references are five bytes
 * (flags, row word, column word) in the reference area; numbers in the constant area are a
 * 10-byte value followed by the text as typed (length byte and text). Tokens are one byte, or
 * three when a word operand follows. Text is in the IIgs (Mac OS Roman) character set.
 * Apple published no layout for this file type (its AppleWorks GS file type note covers only
 * the word processor, $50/$8010). The token values and function order were worked out from
 * formulas typed into AppleWorks GS 1.1 and saved.
 */
final class AppleWorksGSFormula {
	private static final int END = 0x00, CELL = 0x01, NUMBER = 0x02, OPEN = 0x03, CLOSE = 0x04,
			RANGE = 0x05, FIELD = 0x06, COMMA = 0x07, IF_COMMA = 0x08, STRING = 0x09,
			FUNCTION_CLOSE = 0x5D, OPERATOR_END = 0x5E, NEGATE = 0x6A;
	private static final int HLOOKUP = 0x49, VLOOKUP = 0x4B, LOOKUP = 0x53;
	private static final int ROW_DOWN = 0x01, ROW_ABSOLUTE = 0x02, COLUMN_RIGHT = 0x04, COLUMN_ABSOLUTE = 0x08;
	private static final int FIRST_FUNCTION = 10;

	/** Function tokens 10 onward, in AppleWorks GS 1.1's order. A name ending in "(" takes arguments. */
	private static final String[] FUNCTIONS = {
		"Abs(", "Exp(", "Frac(", "Inf", "Int(", "Ln(", "Log(", "Mod(", "Round(", "Sgn(", "Sqrt(", "Avg(",
		"Count(", "Max(", "Min(", "Product(", "Random(", "Stdv(", "Sum(", "Var(", "Acos(", "Asin(", "Atan(",
		"Cos(", "Degrees(", "Pi", "Radians(", "Sin(", "Tan(", "FV(", "IRR(", "NPV(", "Pmt(", "PV(", "Rate(",
		"Term(", "And(", "False", "If(", "IsBlank(", "IsEmpty(", "IsError(", "IsNA(", "IsNumber(",
		"IsString(", "Not(", "Or(", "True", "Concat(", "Len(", "Lower(", "Null", "Position(", "Proper(",
		"SubStr(", "Upper(", "Asc(", "Chr(", "String(", "Val(", "Alert(", "Choose(", "Error", "HLookup(",
		"NA", "VLookup(", "Date(", "Day(", "Month(", "NumDate(", "Today", "Weekday(", "Year(", "Lookup(",
		"Contains(", "Begins(", "Ends(",
	};

	private AppleWorksGSFormula() {}

	/**
	 * @param file the whole file
	 * @param start where the compiled formula starts
	 * @param end where the cell record ends
	 * @param row the cell's row, from 1 (relative references count from it)
	 * @param column the cell's column, from 1
	 */
	static String decompile(byte[] file, int start, int end, int row, int column) {
		if (start + 5 > end) {
			throw new IllegalArgumentException("The compiled formula is too short.");
		}
		int codeOffset = AppleWorksGSSpreadSheetFileFilter.word(file, start);
		int constantOffset = AppleWorksGSSpreadSheetFileFilter.word(file, start + 2);
		if (constantOffset < 4 || codeOffset < constantOffset || start + codeOffset >= end) {
			throw new IllegalArgumentException("The compiled formula header is not valid.");
		}
		StringBuilder text = new StringBuilder();
		int position = start + codeOffset;
		while (true) {
			if (position >= end) {
				throw new IllegalArgumentException("The compiled formula has no end token.");
			}
			int token = file[position] & 0xff;
			boolean operand = token == CELL || token == NUMBER || token == RANGE || token == FIELD
					|| token == IF_COMMA || token == STRING || token == HLOOKUP || token == VLOOKUP || token == LOOKUP;
			int value = operand ? AppleWorksGSSpreadSheetFileFilter.word(file, position + 1) : 0;
			position += operand ? 3 : 1;
			switch (token) {
			case END -> { return text.toString(); }
			case CELL -> text.append(cell(file, start + value, row, column));
			case RANGE -> text.append(cell(file, start + value, row, column)).append("..")
					.append(cell(file, start + value + 5, row, column));
			case NUMBER -> {
				int typed = start + constantOffset + value + 10;
				text.append(text(file, typed + 1, file[typed] & 0xff));
			}
			case STRING -> {
				int constant = start + constantOffset + value;
				text.append('"').append(text(file, constant + 1, file[constant] & 0xff)).append('"');
			}
			case FIELD -> text.append('[').append(text(file, start + value + 1, file[start + value] & 0xff)).append(']');
			case OPEN -> text.append('(');
			case CLOSE, FUNCTION_CLOSE -> text.append(')');
			case COMMA, IF_COMMA -> text.append(',');
			case OPERATOR_END -> { }
			case NEGATE -> text.append('-');
			default -> text.append(name(token));
			}
		}
	}

	private static String name(int token) {
		switch (token) {
		case 0x61: return "^";
		case 0x64: return "*";
		case 0x69: return "/";
		case 0x65: return "+";
		case 0x67: return "-";
		case 0x66: return "=";
		case 0x68: return "<>";
		case 0x6B: return ">";
		case 0x6C: return ">=";
		case 0x6D: return "<=";
		case 0x6E: return "<";
		default:
			if (token >= FIRST_FUNCTION && token < FIRST_FUNCTION + FUNCTIONS.length) {
				return FUNCTIONS[token - FIRST_FUNCTION];
			}
			throw new IllegalArgumentException(String.format("Unknown formula token $%02X.", token));
		}
	}

	/** A cell reference: flags, then row and column words, each absolute or an offset from this cell. */
	static String cell(byte[] file, int offset, int row, int column) {
		int flags = file[offset] & 0xff;
		int rowValue = AppleWorksGSSpreadSheetFileFilter.word(file, offset + 1);
		int columnValue = AppleWorksGSSpreadSheetFileFilter.word(file, offset + 3);
		int targetRow = (flags & ROW_ABSOLUTE) != 0 ? rowValue : (flags & ROW_DOWN) != 0 ? row + rowValue : row - rowValue;
		int targetColumn = (flags & COLUMN_ABSOLUTE) != 0 ? columnValue
				: (flags & COLUMN_RIGHT) != 0 ? column + columnValue : column - columnValue;
		StringBuilder text = new StringBuilder();
		if ((flags & COLUMN_ABSOLUTE) != 0) text.append('$');
		text.append(columnName(targetColumn));
		if ((flags & ROW_ABSOLUTE) != 0) text.append('$');
		return text.append(targetRow).toString();
	}

	/** A, B, ... Z, AA, AB, ... ZZ. */
	static String columnName(int column) {
		if (column < 1) {
			throw new IllegalArgumentException("A cell reference points left of column A.");
		}
		return column <= 26 ? String.valueOf((char) ('A' + column - 1))
				: "" + (char) ('A' + (column - 1) / 26 - 1) + (char) ('A' + (column - 1) % 26);
	}

	private static String text(byte[] file, int offset, int length) {
		return AppleWorksGSSpreadSheetFileFilter.text(file, offset, length);
	}
}
