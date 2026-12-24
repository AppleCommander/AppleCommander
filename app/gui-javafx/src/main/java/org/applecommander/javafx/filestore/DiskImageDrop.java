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
package org.applecommander.javafx.filestore;

import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.FileStoreFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/// Decides which of a list of host files open as disk images. Display-free, so the
/// inspection runs on a background thread.
///
/// A file is a disk image to open when the library recognizes it: it can be read as
/// a source and [org.applecommander.filestore.FileStores#inspect] finds at least one
/// file store in it, exactly as Open does. File names and extensions are not used.
///
/// Where a drop lands decides whether it opens or imports: the file list of an open
/// image imports (as before), and the rest of the window opens. See [FileStoreWindow].
public final class DiskImageDrop {
    /// A recognized disk image and what it holds.
    public record Opened(File file, List<FileStore> fileStores) {}

    /// A file that could not be read at all (missing, a folder, locked), with the error.
    public record Unreadable(File file, Throwable error) {}

    /// What happened to each file, in the order given.
    public record Result(List<Opened> opened, List<File> unrecognized, List<Unreadable> unreadable) {
        /// True when at least one file did not open.
        public boolean hasProblems() {
            return !unrecognized.isEmpty() || !unreadable.isEmpty();
        }
    }

    private DiskImageDrop() {
        // static only
    }

    /// True when the drag holds at least one regular file, so the drop cursor may show.
    /// Cheap enough for drag-over: it does not read the files.
    public static boolean hasCandidates(List<File> files) {
        return files != null && files.stream().anyMatch(File::isFile);
    }

    /// Read and inspect each file. One failure never stops the others.
    public static Result inspect(List<File> files) {
        List<Opened> opened = new ArrayList<>();
        List<File> unrecognized = new ArrayList<>();
        List<Unreadable> unreadable = new ArrayList<>();
        for (File file : files) {
            try {
                FileStoreFactory.Context context = FileStoreWindow.readFile(file);
                if (context.fileStores.isEmpty()) {
                    unrecognized.add(file);
                } else {
                    opened.add(new Opened(file, List.copyOf(context.fileStores)));
                }
            } catch (Throwable t) {
                unreadable.add(new Unreadable(file, t));
            }
        }
        return new Result(List.copyOf(opened), List.copyOf(unrecognized), List.copyOf(unreadable));
    }
}
