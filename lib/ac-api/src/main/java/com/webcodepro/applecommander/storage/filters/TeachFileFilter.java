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
import org.applecommander.util.AppleCharacterSet;
import org.applecommander.util.DataBuffer;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/**
 * Extract the text of an Apple IIgs Teach document (file type $50, auxiliary
 * type $5445) as UTF-8 plain text. The data fork holds the text (IIgs
 * characters, carriage returns between paragraphs); the fonts and rulers in
 * the resource fork are not shown. If the data fork cannot be read (for
 * example, a file with a resource fork on a disk implementation that does not
 * read extended files), the output is one line that says so.
 */
public class TeachFileFilter implements FileFilter {
	/**
	 * Process the given FileEntry and return a byte array with filtered data.
	 */
	public byte[] filter(FileEntry fileEntry) {
		ByteArrayOutputStream byteArray = new ByteArrayOutputStream();
		PrintWriter printWriter = new PrintWriter(new OutputStreamWriter(byteArray, StandardCharsets.UTF_8));
		byte[] data;
		try {
			data = fileEntry.getFileData();
		} catch (IllegalArgumentException ex) {
			printWriter.println("[The text could not be read: " + ex.getMessage() + "]"); //$NON-NLS-1$ //$NON-NLS-2$
			printWriter.flush();
			return byteArray.toByteArray();
		}
		String text = AppleCharacterSet.forIIGSText(DataBuffer.wrap(data));
		int start = 0;
		int end;
		while ((end = text.indexOf('\n', start)) >= 0) {
			printWriter.println(text.substring(start, end));
			start = end + 1;
		}
		if (start < text.length()) printWriter.print(text.substring(start));
		printWriter.flush();
		return byteArray.toByteArray();
	}

	/**
	 * Give suggested file name.
	 */
	public String getSuggestedFileName(FileEntry fileEntry) {
		String fileName = fileEntry.getFilename().trim();
		if (!fileName.toLowerCase().endsWith(".txt")) { //$NON-NLS-1$
			fileName = fileName + ".txt"; //$NON-NLS-1$
		}
		return fileName;
	}
}
