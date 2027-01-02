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
import org.applecommander.converter.AppleWorksDatabaseConverter;
import org.applecommander.converter.DatabaseConverter;
import org.applecommander.util.DataBuffer;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Export an AppleWorks database file to a text file.
 * Current export is limited to a standard comma-separated file (CSV)
 * file format which should be suitable to load into a database or a
 * spreadsheet.
 * <p>
 * The first row holds the category names; then there is one row per
 * record, with one field for every category. The standard (default)
 * values record is not a record and is not exported. Values are quoted
 * (a quote inside a value is doubled); an empty category is an empty field.
 * Reading the file is left to {@link AppleWorksDatabaseConverter}, which
 * the other viewers use as well.
 * <p>
 * See: http://www.gno.org/pub/apple2/doc/apple/filetypes/ftn.19.xxxx
 * <p>
 * Date Created: February 15, 2003
 * @author Rob Greene
 */
public class AppleWorksDataBaseFileFilter implements FileFilter {
	/**
	 * Create an AppleWorksDataBaseFileFilter.
	 */
	public AppleWorksDataBaseFileFilter() {
		super();
	}
	/**
	 * Process the given FileEntry and return a byte array with filtered data.
	 * @see com.webcodepro.applecommander.storage.FileFilter#filter(FileEntry)
	 */
	public byte[] filter(FileEntry fileEntry) {
		ByteArrayOutputStream byteArray = new ByteArrayOutputStream();
		PrintWriter printWriter = new PrintWriter(byteArray, true);
		CsvWriter csv = new CsvWriter(printWriter);
		new AppleWorksDatabaseConverter(DataBuffer.wrap(fileEntry.getFileData())).convert(csv);
		csv.endRow();
		printWriter.flush();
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
	 * Writes the converter's events as CSV rows padded to the category count.
	 */
	private static class CsvWriter implements DatabaseConverter.EventHandler, DatabaseConverter.RowHandler {
		private final PrintWriter out;
		private final List<String> row = new ArrayList<>();
		private int columns;
		private boolean inRow;

		CsvWriter(PrintWriter out) {
			this.out = out;
		}
		@Override
		public void name(String name) {
			// not part of the CSV
		}
		@Override
		public void headers(List<DatabaseConverter.ColumnHeader> headers) {
			columns = headers.size();
			out.println(String.join(",", headers.stream() //$NON-NLS-1$
					.map(h -> quote(h.text())).toList()));
		}
		@Override
		public DatabaseConverter.RowHandler newRow() {
			endRow();
			inRow = true;
			return this;
		}
		void endRow() {
			if (!inRow) return;
			while (row.size() < columns) row.add(""); //$NON-NLS-1$
			out.println(String.join(",", row)); //$NON-NLS-1$
			row.clear();
			inRow = false;
		}
		@Override
		public void emptyValue() {
			row.add(""); //$NON-NLS-1$
		}
		@Override
		public void stringValue(String string) {
			row.add(quote(string));
		}
		@Override
		public void integerValue(String fmt, int value) {
			row.add(quote(String.format(fmt, value)));
		}
		@Override
		public void dateValue(DateTimeFormatter formatter, LocalDate date) {
			row.add(quote(formatter.format(date)));
		}
		@Override
		public void timeValue(DateTimeFormatter formatter, LocalTime time) {
			row.add(quote(formatter.format(time)));
		}
	}
}
