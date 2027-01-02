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
import org.applecommander.converter.Alignment;
import org.applecommander.converter.AppleWorksSpreadsheetConverter;
import org.applecommander.converter.SpreadsheetConverter;
import org.applecommander.util.DataBuffer;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Export an AppleWorks SpreadSheet file. 
 * The spread-sheet file starts with a 300 byte header, followed by
 * multiple cells.
 * <p>
 * Each spreadsheet row becomes one CSV line, so a cell keeps its row and
 * column: missing rows are blank lines and skipped cells are empty fields.
 * Numbers are written plainly; labels are quoted (a quote inside is doubled);
 * a formula cell is written as its quoted formula, as before. Reading the
 * file is left to {@link AppleWorksSpreadsheetConverter}, which the other
 * viewers use as well.
 * <p>
 * See: http://www.gno.org/pub/apple2/doc/apple/filetypes/ftn.1b.xxxx
 * <p>
 * Date Created: Feb 23, 2003
 * @author Rob Greene
 */
public class AppleWorksSpreadSheetFileFilter implements FileFilter {
	/**
	 * Process the given FileEntry and return a byte array with filtered data.
	 * @see com.webcodepro.applecommander.storage.FileFilter#filter(FileEntry)
	 */
	public byte[] filter(FileEntry fileEntry) {
		ByteArrayOutputStream byteArray = new ByteArrayOutputStream();
		PrintWriter printWriter = new PrintWriter(byteArray, true);
		CsvWriter csv = new CsvWriter(printWriter);
		new AppleWorksSpreadsheetConverter(DataBuffer.wrap(fileEntry.getFileData())).convert(csv);
		csv.endRow();
		printWriter.flush();
		// return CSV file:
		return byteArray.toByteArray();
	}
	/**
	 * Give suggested file name.
	 * @see com.webcodepro.applecommander.storage.FileFilter#getSuggestedFileName(FileEntry)
	 */
	public String getSuggestedFileName(FileEntry fileEntry) {
		return fileEntry.getFilename() + ".csv"; //$NON-NLS-1$
	}
	/**
	 * Quote a CSV field: wrap it in quotes and double any quote inside.
	 */
	protected static String quote(String value) {
		return '"' + value.replace("\"", "\"\"") + '"'; //$NON-NLS-1$ //$NON-NLS-2$
	}
	/**
	 * Write a number without exponent, grouping or trailing zeros, the same in every locale.
	 */
	protected static String number(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return ""; //$NON-NLS-1$
		}
		return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}

	/**
	 * Writes the converter's events as CSV lines, one line per spreadsheet row.
	 */
	private static class CsvWriter implements SpreadsheetConverter.EventHandler {
		private final PrintWriter out;
		private final List<String> row = new ArrayList<>();
		private int rowNumber = 0;	// rows written so far

		CsvWriter(PrintWriter out) {
			this.out = out;
		}
		@Override
		public void name(String name) {
			// not part of the CSV
		}
		@Override
		public void setRowNumber(int number) {
			endRow();
			while (rowNumber < number - 1) {
				out.println();
				rowNumber++;
			}
			rowNumber++;
		}
		void endRow() {
			if (rowNumber == 0) return;
			out.println(String.join(",", row)); //$NON-NLS-1$
			row.clear();
		}
		@Override
		public void emptyCell() {
			row.add(""); //$NON-NLS-1$
		}
		@Override
		public void numberCell(String fmt, double value) {
			row.add(number(value));
		}
		@Override
		public void numberFormulaCell(String fmt, double value, String expression) {
			row.add(quote(expression));
		}
		@Override
		public void stringCell(String string, Alignment alignment) {
			row.add(quote(string));
		}
		@Override
		public void stringFormulaCell(String string, Alignment alignment, String expression) {
			row.add(quote(expression));
		}
		@Override
		public void dateCell(DateTimeFormatter formatter, LocalDate date) {
			row.add(quote(formatter.format(date)));
		}
		@Override
		public void dateFormulaCell(DateTimeFormatter formatter, LocalDate date, String expression) {
			row.add(quote(expression));
		}
	}
}
