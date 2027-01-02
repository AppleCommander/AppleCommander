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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

import org.applecommander.applesingle.AppleSingle;

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosDiskSizeDoesNotMatchException;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import com.webcodepro.applecommander.ui.ImportSpecification;
import com.webcodepro.applecommander.ui.swt.util.BackgroundWork;

/**
 * Imports files into a directory on a background thread, one file per step.
 * It touches no widgets: progress and the resize question go through the
 * {@link BackgroundWork.Context} to the user-interface thread. The result is
 * the number of files imported; files imported before a cancel stay.
 */
class ImportFilesTask implements BackgroundWork.Task<Integer> {
	/** Progress callback; runs on the user-interface thread. */
	interface Progress {
		void beforeFile(int index, int total, ImportSpecification spec);
	}

	private final List<ImportSpecification> specs;
	private final DirectoryEntry directory;
	private final FormattedDisk rawDisk;
	private final Progress progress;
	private final Supplier<Boolean> resizeQuestion;

	/**
	 * @param rawDisk the disk that receives raw file imports
	 * @param resizeQuestion asks the user whether to resize a ProDOS image;
	 *        runs on the user-interface thread
	 */
	ImportFilesTask(List<ImportSpecification> specs, DirectoryEntry directory,
			FormattedDisk rawDisk, Progress progress, Supplier<Boolean> resizeQuestion) {
		this.specs = List.copyOf(specs);
		this.directory = directory;
		this.rawDisk = rawDisk;
		this.progress = progress;
		this.resizeQuestion = resizeQuestion;
	}

	@Override
	public Integer run(BackgroundWork.Context context) throws Exception {
		int imported = 0;
		for (int i=0; i<specs.size(); i++) {
			ImportSpecification spec = specs.get(i);
			final int index = i;
			context.onUiThread(() -> progress.beforeFile(index, specs.size(), spec));
			if (context.isCancelled()) {
				break;
			}
			importFile(context, spec);
			imported++;
		}
		return imported;
	}

	private void importFile(BackgroundWork.Context context, ImportSpecification spec) throws Exception {
		byte[] fileData = null;
		if (spec.hasFileData()) {
			fileData = spec.getFileData();
		} else {
			fileData = Files.readAllBytes(Path.of(spec.getSourceFilename()));
		}
		FileEntry fileEntry = directory.createFile();
		fileEntry.setFilename(spec.getTargetFilename());
		fileEntry.setFiletype(spec.getFiletype());
		if (spec.isRawFileImport()) {
			rawDisk.setFileData(fileEntry, fileData);
		} else {
			if (AppleSingle.test(fileData)) {
				AppleSingle as = AppleSingle.read(fileData);
				fileData = as.getDataFork();
			}
			if (fileEntry.needsAddress()) {
				fileEntry.setAddress(spec.getAddress());
			}
			try {
				fileEntry.setFileData(fileData);
			} catch (ProdosDiskSizeDoesNotMatchException ex) {
				if (Boolean.TRUE.equals(context.callOnUiThread(resizeQuestion))) {
					ProdosFormatDisk prodosDisk = (ProdosFormatDisk)
						fileEntry.getFormattedDisk();
					prodosDisk.resizeDiskImage();
					fileEntry.setFileData(fileData);
				}
			}
		}
	}
}
