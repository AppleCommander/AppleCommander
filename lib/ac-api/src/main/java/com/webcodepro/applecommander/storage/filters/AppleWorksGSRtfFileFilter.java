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
import org.applecommander.converter.AppleWorksGSRichTextReader;
import org.applecommander.converter.RtfWriter;

import java.nio.charset.StandardCharsets;

/**
 * Export an AppleWorks GS word processor document (GWP, file type $50,
 * auxiliary type $8010) as RTF with its formatting: font family names, sizes,
 * bold, italic, underline, outline, shadow, superscript, subscript, colors,
 * paragraph justification, line spacing, margins, first-line indent, tab
 * stops, page breaks, and the running header and footer with their page
 * number, date and time fields. See {@link AppleWorksGSRichTextReader} for
 * what is read and the page geometry it assumes.
 * <p>
 * The plain text export is {@link AppleWorksGSWordProcessorFileFilter}.
 */
public class AppleWorksGSRtfFileFilter implements FileFilter {
	public byte[] filter(FileEntry fileEntry) {
		String rtf = RtfWriter.write(AppleWorksGSRichTextReader.read(fileEntry.getFileData()));
		return rtf.getBytes(StandardCharsets.US_ASCII);
	}

	public String getSuggestedFileName(FileEntry fileEntry) {
		return rtfName(fileEntry);
	}

	/** The file name with ".rtf" added, unless it already ends so. */
	static String rtfName(FileEntry fileEntry) {
		String fileName = fileEntry.getFilename().trim();
		if (!fileName.toLowerCase().endsWith(".rtf")) { //$NON-NLS-1$
			fileName = fileName + ".rtf"; //$NON-NLS-1$
		}
		return fileName;
	}
}