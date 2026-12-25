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
package com.webcodepro.applecommander.ui.swt.util;

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.DiskException;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import com.webcodepro.applecommander.util.readerwriter.FileEntryReader;
import com.webcodepro.applecommander.util.readerwriter.FileEntryWriter;
import com.webcodepro.applecommander.util.readerwriter.OverrideFileEntryReader;
import org.applecommander.applesingle.AppleSingle;
import org.applecommander.applesingle.FileDatesInfo;
import org.applecommander.applesingle.ProdosFileInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/**
 * Copies files dragged into a disk window: files from another disk (name, type, auxiliary
 * type, lock and dates kept, folders with their contents) and files dropped from the
 * desktop (AppleSingle files keep what they carry; others get the type import suggests).
 * A name the directory already has is skipped, never overwritten.
 */
public final class FileCopier {
	private FileCopier() {
	}

	/**
	 * What a drop did: the names copied, the names skipped because they were already there,
	 * and the type changes a disk that cannot store a type forced (such as "ICONS: ICN became B").
	 */
	public record Result(List<String> copied, List<String> skipped, List<String> typeChanges) {
		public Result() {
			this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		}
	}

	/** Copy files and folders from a disk into the directory. */
	public static Result copy(DirectoryEntry target, List<FileEntry> sources) throws DiskException {
		Result result = new Result();
		for (FileEntry source : sources) {
			copy(target, source, result);
		}
		return result;
	}

	private static void copy(DirectoryEntry target, FileEntry source, Result result) throws DiskException {
		if (source.isDeleted()) return;
		String name = target.getFormattedDisk().getSuggestedFilename(source.getFilename().trim());
		Optional<FileEntry> existing = NameRules.existing(target, name, null);
		if (source.isDirectory()) {
			if (!target.getFormattedDisk().canCreateDirectories()) {
				result.skipped().add(name);
				return;
			}
			DirectoryEntry folder;
			if (existing.isEmpty()) {
				folder = target.createDirectory(name);
			} else if (existing.get().isDirectory()) {
				folder = (DirectoryEntry) existing.get();
			} else {
				result.skipped().add(name);
				return;
			}
			for (FileEntry child : ((DirectoryEntry) source).getFiles()) {
				copy(folder, child, result);
			}
			return;
		}
		write(target, FileEntryReader.get(source), name, existing, result);
	}

	/** Import files dropped from the desktop into the directory. */
	public static Result importFiles(DirectoryEntry target, List<Path> paths) throws DiskException, IOException {
		Result result = new Result();
		for (Path path : paths) {
			if (Files.isDirectory(path)) {
				result.skipped().add(path.getFileName().toString());
				continue;
			}
			FileEntryReader reader = reader(target.getFormattedDisk(), path.getFileName().toString(), Files.readAllBytes(path));
			String name = target.getFormattedDisk().getSuggestedFilename(reader.getFilename().orElseThrow());
			write(target, reader, name, NameRules.existing(target, name, null), result);
		}
		return result;
	}

	/** How a desktop file is imported: from its AppleSingle wrapper, or with the type import suggests for its name. */
	static FileEntryReader reader(FormattedDisk disk, String fileName, byte[] data) throws IOException {
		OverrideFileEntryReader.Builder builder = OverrideFileEntryReader.builder();
		if (AppleSingle.test(data)) {
			AppleSingle as = AppleSingle.read(data);
			ProdosFileInfo info = as.getProdosFileInfo();
			if (info != null && as.getDataFork() != null) {
				String fileType = ProdosFormatDisk.getFiletype(info.getFileType());
				builder.filename(Optional.ofNullable(as.getRealName()).orElse(fileName))
						.prodosFiletype(fileType)
						.locked((info.getAccess() & 0xc2) != 0xc2)
						.fileData(as.getDataFork())
						.resourceData(Optional.ofNullable(as.getResourceFork()))
						.auxiliaryType(info.getAuxType());
				if (ProdosFormatDisk.fileTypeNeedsAddress(fileType)) {
					builder.binaryAddress(info.getAuxType());
				}
				FileDatesInfo dates = as.getFileDatesInfo();
				if (dates != null) {
					builder.creationDate(Date.from(dates.getCreationInstant()))
							.lastModificationDate(Date.from(dates.getModificationInstant()));
				}
				return builder.build();
			}
		}
		String prodosType = disk.toProdosFiletype(disk.getSuggestedFiletype(fileName));
		builder.filename(fileName).prodosFiletype(prodosType).fileData(data);
		if (ProdosFormatDisk.fileTypeNeedsAddress(prodosType)) {
			builder.binaryAddress(0x2000);
		}
		return builder.build();
	}

	/** How storing a ProDOS type on this disk changes it (DOS 3.3 has eight types), or empty. */
	static Optional<String> typeChange(FormattedDisk disk, String name, String prodosType) {
		if (disk instanceof ProdosFormatDisk) return Optional.empty();
		try {
			String stored = disk.toNativeFiletype(prodosType);
			if (prodosType.equalsIgnoreCase(disk.toProdosFiletype(stored))) return Optional.empty();
			return Optional.of(String.format("%s: %s became %s", name, prodosType, stored));
		} catch (RuntimeException e) {
			return Optional.empty();
		}
	}

	private static void write(DirectoryEntry target, FileEntryReader source, String name,
			Optional<FileEntry> existing, Result result) throws DiskException {
		if (existing.isPresent()) {
			result.skipped().add(name);
			return;
		}
		FileEntry file = target.createFile();
		FileEntryWriter writer = FileEntryWriter.get(file);
		writer.setFilename(name);
		source.getProdosFiletype().ifPresent(writer::setProdosFiletype);
		source.getProdosFiletype().flatMap(type -> typeChange(target.getFormattedDisk(), name, type))
				.ifPresent(result.typeChanges()::add);
		source.isLocked().ifPresent(writer::setLocked);
		source.getBinaryAddress().ifPresent(writer::setBinaryAddress);
		source.getBinaryLength().ifPresent(writer::setBinaryLength);
		source.getAuxiliaryType().ifPresent(writer::setAuxiliaryType);
		source.getCreationDate().ifPresent(writer::setCreationDate);
		if (source.getFileData().isPresent() && source.getResourceData().isPresent()) {
			writer.setFileData(source.getFileData().get(), source.getResourceData().get());
		} else {
			source.getFileData().ifPresent(writer::setFileData);
		}
		// Last, since writing the data changes it.
		source.getLastModificationDate().ifPresent(writer::setLastModificationDate);
		result.copied().add(name);
	}
}
