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
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import org.applecommander.converter.RtfWriter;
import org.applecommander.converter.TeachRichTextReader;

import java.nio.charset.StandardCharsets;

/**
 * Export an Apple IIgs Teach document (file type $50, auxiliary type $5445)
 * as RTF: the text from the data fork, with the fonts, sizes, faces (bold,
 * italic, underline, outline, shadow), colors, justification, margins,
 * first-line indent and tab stops from the style block in the resource fork.
 * A file without a readable resource fork (for example one copied without
 * it) comes out in Teach's default Shaston 8. See
 * {@link TeachRichTextReader}.
 * <p>
 * The plain text export is {@link TeachFileFilter}.
 */
public class TeachRtfFileFilter implements FileFilter {
	public byte[] filter(FileEntry fileEntry) {
		byte[] resourceFork = null;
		if (fileEntry instanceof ProdosFileEntry prodos && prodos.isExtendedFile()) {
			resourceFork = prodos.getResourceForkData();
		}
		String rtf = RtfWriter.write(TeachRichTextReader.read(fileEntry.getFileData(), resourceFork));
		return rtf.getBytes(StandardCharsets.US_ASCII);
	}

	public String getSuggestedFileName(FileEntry fileEntry) {
		return AppleWorksGSRtfFileFilter.rtfName(fileEntry);
	}
}