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
package org.applecommander.javafx.settings;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * The most recently opened disk images, newest first. Immutable: every change
 * returns a new list. Paths are compared after being made absolute and
 * normalized, so the same image reached two ways is listed once. Stored as
 * one line per path.
 */
public final class RecentFiles {
    /** How many images the Recent menu shows. */
    public static final int DEFAULT_LIMIT = 8;

    private final int limit;
    private final List<String> paths;

    /** Build a list from stored paths (newest first), dropping blanks and duplicates, capped at limit. */
    public RecentFiles(int limit, List<String> paths) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be at least 1");
        }
        this.limit = limit;
        List<Path> seen = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        for (String path : paths) {
            Path normalized = normalize(path);
            if (normalized == null || seen.contains(normalized)) {
                continue;
            }
            seen.add(normalized);
            kept.add(normalized.toString());
            if (kept.size() == limit) {
                break;
            }
        }
        this.paths = Collections.unmodifiableList(kept);
    }

    /** An empty list with the default limit. */
    public static RecentFiles empty() {
        return new RecentFiles(DEFAULT_LIMIT, List.of());
    }

    /** The paths, newest first. */
    public List<String> paths() {
        return paths;
    }

    /** Put a path first; an existing entry for it moves up, and the oldest falls off past the limit. */
    public RecentFiles add(String path) {
        List<String> updated = new ArrayList<>();
        updated.add(path);
        updated.addAll(paths);
        return new RecentFiles(limit, updated);
    }

    /** Remove a path, if listed. */
    public RecentFiles remove(String path) {
        Path target = normalize(path);
        List<String> updated = new ArrayList<>(paths);
        updated.removeIf(p -> Path.of(p).equals(target));
        return new RecentFiles(limit, updated);
    }

    /** Keep only the paths that still name a regular file. */
    public RecentFiles existing() {
        return retain(p -> Files.isRegularFile(Path.of(p)));
    }

    /** Keep only the paths the test accepts. */
    public RecentFiles retain(Predicate<String> test) {
        List<String> updated = new ArrayList<>(paths);
        updated.removeIf(test.negate());
        return new RecentFiles(limit, updated);
    }

    /** One path per line, newest first. */
    public String encode() {
        return String.join("\n", paths);
    }

    /** Read the form written by {@link #encode()}; null or blank text gives an empty list. */
    public static RecentFiles decode(String text, int limit) {
        if (text == null || text.isBlank()) {
            return new RecentFiles(limit, List.of());
        }
        return new RecentFiles(limit, List.of(text.split("\\R")));
    }

    private static Path normalize(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        try {
            return Path.of(path.strip()).toAbsolutePath().normalize();
        } catch (InvalidPathException ex) {
            return null;
        }
    }
}
