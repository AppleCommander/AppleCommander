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
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;

import java.util.Optional;

/**
 * Names typed for renaming a volume or a file, or for a new directory, made valid for the
 * disk's operating system the way import does, and checked against the names already there.
 */
public final class NameRules {
	private NameRules() {
	}

	/** True when the disk's volume can be renamed (DOS 3.3 volume number, ProDOS and Pascal names). */
	public static boolean canRenameVolume(FormattedDisk disk) {
		return disk instanceof DosFormatDisk || disk instanceof ProdosFormatDisk || disk instanceof PascalFormatDisk;
	}

	/**
	 * The volume name to store for what was typed: ProDOS rules (15 characters, a letter
	 * first, letters, digits and periods), or Pascal's 7 characters. Empty when nothing usable
	 * was typed.
	 */
	public static Optional<String> volumeName(FormattedDisk disk, String typed) {
		if (disk instanceof DosFormatDisk) {
			// A DOS 3.3 volume is a number; setDiskName checks it.
			return typed == null || typed.isBlank() ? Optional.empty() : Optional.of(typed.strip());
		}
		String name = fileName(disk, typed).orElse(null);
		if (name == null) {
			return Optional.empty();
		}
		if (disk instanceof PascalFormatDisk) {
			name = name.substring(0, Math.min(name.length(), 7));
		}
		return Optional.of(name);
	}

	/** The file or directory name to store for what was typed; empty when nothing usable was typed. */
	public static Optional<String> fileName(FormattedDisk disk, String typed) {
		if (typed == null || typed.strip().isEmpty()) {
			return Optional.empty();
		}
		String name = disk.getSuggestedFilename(typed.strip());
		return name == null || name.isEmpty() ? Optional.empty() : Optional.of(name);
	}

	/**
	 * An entry in {@code directory}, other than {@code except}, already named {@code name}
	 * (case is ignored, as ProDOS and Pascal ignore it).
	 */
	public static Optional<FileEntry> existing(DirectoryEntry directory, String name, FileEntry except)
			throws DiskException {
		// Entries are compared by name: getFiles() may build new entry objects on each call, and
		// a directory cannot hold two entries of the same name.
		String self = except == null ? null : except.getFilename().trim();
		for (FileEntry entry : directory.getFiles()) {
			String other = entry.getFilename().trim();
			if (!entry.isDeleted() && other.equalsIgnoreCase(name) && !other.equalsIgnoreCase(self)) {
				return Optional.of(entry);
			}
		}
		return Optional.empty();
	}
}
