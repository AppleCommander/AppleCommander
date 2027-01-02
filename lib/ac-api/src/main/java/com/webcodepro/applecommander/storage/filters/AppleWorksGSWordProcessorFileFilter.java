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
import org.applecommander.converter.AppleWorksGSWordProcessorConverter;
import org.applecommander.converter.WordProcessorConverter;
import org.applecommander.converter.WordProcessorConverter.Control;
import org.applecommander.converter.WordProcessorConverter.DocumentSection;
import org.applecommander.resource.FontFamily;
import org.applecommander.util.DataBuffer;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/**
 * Extract the text of an AppleWorks GS word processor document
 * (GWP, file type $50, auxiliary type $8010) as UTF-8 plain text: one line per
 * paragraph, tabs kept. Fonts, styles, sizes, colors and rulers are not shown;
 * page number, date and time placeholders are shown as [Page#], [Date] and
 * [Time], as the AppleWorks filter does. Only the body is output; the running
 * header and footer are left out. Reading the file is left to
 * {@link AppleWorksGSWordProcessorConverter}, which the other viewers use as well.
 * <p>
 * A damaged file gives the text that could be read. When the body itself is
 * cut short, a last line says so.
 * <p>
 * AppleWorks GS shares only its name with AppleWorks: the files have nothing
 * else in common, so this is a separate filter.
 */
public class AppleWorksGSWordProcessorFileFilter implements FileFilter {
	/**
	 * Process the given FileEntry and return a byte array with filtered data.
	 */
	public byte[] filter(FileEntry fileEntry) {
		ByteArrayOutputStream byteArray = new ByteArrayOutputStream();
		PrintWriter printWriter = new PrintWriter(new OutputStreamWriter(byteArray, StandardCharsets.UTF_8));
		PlainText text = new PlainText();
		try {
			new AppleWorksGSWordProcessorConverter(DataBuffer.wrap(fileEntry.getFileData())).convert(text);
		} catch (RuntimeException ex) {
			text.damaged();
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

	/**
	 * Collects the body text from word processor events.
	 */
	static class PlainText implements WordProcessorConverter.EventHandler {
		/** The last line of a file whose body could not be read to its end. */
		static final String DAMAGED = "[The rest of this document could not be read]"; //$NON-NLS-1$
		private final StringBuilder body = new StringBuilder();
		private DocumentSection section = DocumentSection.BODY;
		/** The converter reads the header only after the whole body. */
		private boolean bodyComplete;

		@Override
		public void name(String name) {
			// not part of the text
		}
		@Override
		public void text(String text) {
			append(text);
		}
		@Override
		public void control(Control control, int... args) {
			switch (control) {
				case SHOW_PAGE_NUMBER -> append("[Page#]"); //$NON-NLS-1$
				case PRINT_DATE -> append("[Date]"); //$NON-NLS-1$
				case PRINT_TIME -> append("[Time]"); //$NON-NLS-1$
				case NONBREAKING_SPACE -> append(" "); //$NON-NLS-1$
				default -> { /* formatting is not shown */ }
			}
		}
		@Override
		public void section(DocumentSection documentSection) {
			this.section = documentSection;
			if (documentSection != DocumentSection.BODY) bodyComplete = true;
		}
		@Override
		public void font(FontFamily fontFamily) {
			// formatting is not shown
		}
		private void append(String text) {
			if (section == DocumentSection.BODY) body.append(text);
		}
		/** Called when reading stopped at damage: note it if the body is incomplete. */
		void damaged() {
			if (bodyComplete) return;
			if (!body.isEmpty() && body.charAt(body.length() - 1) != '\n') body.append('\n');
			body.append(DAMAGED).append('\n');
		}
		/** Print the body with the platform's line endings, as the other text filters do. */
		void print(PrintWriter out) {
			String text = body.toString();
			int start = 0;
			int end;
			while ((end = text.indexOf('\n', start)) >= 0) {
				out.println(text.substring(start, end));
				start = end + 1;
			}
			if (start < text.length()) out.print(text.substring(start));
		}
	}
}
