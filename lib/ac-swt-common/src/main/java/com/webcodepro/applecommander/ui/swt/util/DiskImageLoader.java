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

import com.webcodepro.applecommander.storage.DiskFactory;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import org.applecommander.source.Source;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Reads and recognizes disk images with the same detection that File &gt; Open
 * uses ({@link Sources} and {@link Disks}). Display-free, so it runs on a
 * background thread; nothing here touches a widget.
 */
public final class DiskImageLoader {
	/** A recognized image and its disks. */
	public record Loaded(String path, FormattedDisk[] disks) {}

	/** A file that could not be read at all, with the error. */
	public record Unreadable(String path, Throwable error) {}

	/** What happened to each path, in the order given. */
	public record Result(List<Loaded> loaded, List<String> unrecognized, List<Unreadable> unreadable) {
		/** True when at least one path did not open. */
		public boolean hasProblems() {
			return !unrecognized.isEmpty() || !unreadable.isEmpty();
		}
	}

	private DiskImageLoader() {
		// static only
	}

	/**
	 * Read each path. A path that is read but not recognized as a disk image is
	 * listed as unrecognized; one that cannot be read (missing, a folder, locked)
	 * is listed as unreadable. One failure never stops the others.
	 */
	public static Result load(List<String> paths) {
		List<Loaded> loaded = new ArrayList<>();
		List<String> unrecognized = new ArrayList<>();
		List<Unreadable> unreadable = new ArrayList<>();
		for (String path : paths) {
			try {
				Optional<Source> source = Sources.create(path);
				if (source.isEmpty()) {
					unreadable.add(new Unreadable(path, new java.io.IOException("Unable to read " + path)));
					continue;
				}
				DiskFactory.Context ctx = Disks.inspect(source.get());
				if (ctx.disks.isEmpty()) {
					unrecognized.add(path);
				} else {
					loaded.add(new Loaded(path, ctx.disks.toArray(new FormattedDisk[0])));
				}
			} catch (Throwable t) {
				unreadable.add(new Unreadable(path, t));
			}
		}
		return new Result(List.copyOf(loaded), List.copyOf(unrecognized), List.copyOf(unreadable));
	}
}
