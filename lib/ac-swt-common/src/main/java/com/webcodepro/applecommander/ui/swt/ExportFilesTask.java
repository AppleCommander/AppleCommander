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
package com.webcodepro.applecommander.ui.swt;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.List;

import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.ui.swt.util.BackgroundWork;
import com.webcodepro.applecommander.util.AppleUtil;

/**
 * Exports files to the host on a background thread, one file per step.
 * Filtering and writing happen on the background thread; it touches no
 * widgets. Questions (where to save, whether to overwrite, whether to go on
 * after an error) are asked on the user-interface thread through the
 * {@link BackgroundWork.Context} while the task waits. The result is the
 * number of files written; files written before a cancel stay.
 */
class ExportFilesTask implements BackgroundWork.Task<Integer> {
	/** Progress callback; runs on the user-interface thread. */
	interface Progress {
		void beforeFile(int index, int total, FileEntry entry);
	}

	/** Questions for the user; each runs on the user-interface thread. */
	interface Questions {
		/**
		 * Ask where to save one file, when no folder was chosen up front.
		 * Returns the host file name, or null to skip the file.
		 */
		String chooseFilename(FileEntry entry);
		/** Ask whether to replace an existing host file. */
		boolean overwrite(String filename);
		/** Report a failed export; returns true to go on with the next file. */
		boolean continueAfterError(String filename, String errorMessage);
	}

	private final List<FileEntry> entries;
	private final FileFilter fileFilter;
	private final String directory;
	private final Progress progress;
	private final Questions questions;

	/**
	 * @param fileFilter the filter to apply, or null to export the raw file data
	 * @param directory the folder to export into, or null to ask for each file
	 */
	ExportFilesTask(List<FileEntry> entries, FileFilter fileFilter, String directory,
			Progress progress, Questions questions) {
		this.entries = List.copyOf(entries);
		this.fileFilter = fileFilter;
		this.directory = directory;
		this.progress = progress;
		this.questions = questions;
	}

	@Override
	public Integer run(BackgroundWork.Context context) {
		int exported = 0;
		for (int i=0; i<entries.size(); i++) {
			FileEntry entry = entries.get(i);
			final int index = i;
			context.onUiThread(() -> progress.beforeFile(index, entries.size(), entry));
			if (context.isCancelled()) {
				break;
			}
			String filename = (directory == null)
					? context.callOnUiThread(() -> questions.chooseFilename(entry))
					: directory + File.separator + AppleUtil.getNiceFilename(suggestedName(entry));
			if (filename == null) {
				continue;	// the user skipped this file
			}
			File file = new File(filename);
			if (file.exists() && !Boolean.TRUE.equals(
					context.callOnUiThread(() -> questions.overwrite(filename)))) {
				continue;	// do not overwrite the file
			}
			try {
				byte[] data = (fileFilter != null)
						? fileFilter.filter(entry)
						: entry.getFormattedDisk().getFileData(entry);
				try (OutputStream outputStream = new FileOutputStream(file)) {
					outputStream.write(data);
				}
				exported++;
			} catch (Exception ex) {
				String errorMessage = ex.getMessage();
				if (errorMessage == null) {
					errorMessage = ex.getClass().getName();
				}
				final String message = errorMessage;
				if (!Boolean.TRUE.equals(context.callOnUiThread(
						() -> questions.continueAfterError(filename, message)))) {
					break;
				}
			}
		}
		return exported;
	}

	private String suggestedName(FileEntry entry) {
		return (fileFilter != null) ? fileFilter.getSuggestedFileName(entry) : entry.getFilename();
	}
}
