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
import org.applecommander.converter.WordPerfectConverter;
import org.applecommander.util.DataBuffer;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/**
 * Extract the body text of a WordPerfect for the Apple II document (file type
 * $A0) as UTF-8 plain text, using the same converter as the JavaFX document
 * view. Headers, footers and formatting are not in the text. A damaged
 * document gives the text read before the damage.
 */
public class WordPerfectFileFilter implements FileFilter {
	/**
	 * Process the given FileEntry and return a byte array with filtered data.
	 */
	public byte[] filter(FileEntry fileEntry) {
		ByteArrayOutputStream byteArray = new ByteArrayOutputStream();
		PrintWriter printWriter = new PrintWriter(new OutputStreamWriter(byteArray, StandardCharsets.UTF_8));
		AppleWorksGSWordProcessorFileFilter.PlainText text = new AppleWorksGSWordProcessorFileFilter.PlainText();
		try {
			new WordPerfectConverter(DataBuffer.wrap(fileEntry.getFileData())).convert(text);
		} catch (RuntimeException ex) {
			// The converter reads past the end of a truncated command; keep what was read.
		}
		text.print(printWriter);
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
