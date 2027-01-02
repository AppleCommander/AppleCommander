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
package com.webcodepro.applecommander.storage;

import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosDirectoryEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;

import java.util.ArrayList;
import java.util.List;

/**
 * Changes the order of entries in a DOS 3.3 catalog or a ProDOS directory, as a user does
 * by dragging rows in a file list. No file data moves.
 */
public final class DirectoryOrder {
	private DirectoryOrder() {
	}

	/** True when the entries of this directory can be put in another order. */
	public static boolean canReorder(DirectoryEntry directory) {
		if (directory == null) return false;
		FormattedDisk disk = directory.getFormattedDisk();
		if (disk == null || !disk.canCreateFile()) return false;
		return (disk instanceof DosFormatDisk && directory == disk)
				|| (disk instanceof ProdosFormatDisk && (directory == disk || directory instanceof ProdosDirectoryEntry));
	}

	/**
	 * The names of the directory's entries (deleted ones left out) after moving some of them
	 * so they come just before the entry at {@code beforeIndex} of the current order
	 * ({@code size} or more puts them last). The moved entries keep their order among themselves.
	 */
	public static List<String> moved(List<String> current, List<String> moving, int beforeIndex) {
		List<String> rest = new ArrayList<>();
		int insertAt = 0;
		for (int i = 0; i < current.size(); i++) {
			String name = current.get(i);
			if (containsIgnoreCase(moving, name)) continue;
			if (i < beforeIndex) insertAt++;
			rest.add(name);
		}
		List<String> result = new ArrayList<>(rest.subList(0, insertAt));
		for (String name : current) {
			if (containsIgnoreCase(moving, name)) result.add(name);
		}
		result.addAll(rest.subList(insertAt, rest.size()));
		return result;
	}

	/** Move entries one place up ({@code -1}) or down ({@code +1}) as a group; the names after the move. */
	public static List<String> step(List<String> current, List<String> moving, int direction) {
		int first = -1, last = -1;
		for (int i = 0; i < current.size(); i++) {
			if (containsIgnoreCase(moving, current.get(i))) {
				if (first < 0) first = i;
				last = i;
			}
		}
		if (first < 0) return current;
		if (direction < 0) return moved(current, moving, Math.max(0, first - 1));
		return moved(current, moving, Math.min(current.size(), last + 2));
	}

	/** The names of the directory's entries in catalog order, deleted ones left out. */
	public static List<String> names(DirectoryEntry directory) throws DiskException {
		List<String> names = new ArrayList<>();
		for (FileEntry entry : directory.getFiles()) {
			if (!entry.isDeleted()) names.add(entry.getFilename().trim());
		}
		return names;
	}

	/** Put the directory's entries in this order. */
	public static void apply(DirectoryEntry directory, List<String> order) throws DiskException {
		FormattedDisk disk = directory.getFormattedDisk();
		if (!canReorder(directory)) {
			throw new IllegalArgumentException("Only DOS 3.3 catalogs and ProDOS directories can be reordered.");
		}
		if (disk instanceof DosFormatDisk dos) {
			dos.reorderCatalog(order);
		} else {
			((ProdosFormatDisk) disk).reorderDirectory(directory, order);
		}
	}

	private static boolean containsIgnoreCase(List<String> names, String name) {
		for (String n : names) {
			if (n.trim().equalsIgnoreCase(name.trim())) return true;
		}
		return false;
	}
}
