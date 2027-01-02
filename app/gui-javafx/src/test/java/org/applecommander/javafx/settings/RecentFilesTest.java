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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class RecentFilesTest {
    private static String abs(Path path) {
        return path.toAbsolutePath().normalize().toString();
    }

    @Test
    public void addPutsNewestFirst(@TempDir Path dir) {
        RecentFiles recent = RecentFiles.empty()
                .add(abs(dir.resolve("a.dsk")))
                .add(abs(dir.resolve("b.dsk")));
        assertEquals(List.of(abs(dir.resolve("b.dsk")), abs(dir.resolve("a.dsk"))), recent.paths());
    }

    @Test
    public void addingAgainMovesToTopWithoutDuplicate(@TempDir Path dir) {
        String a = abs(dir.resolve("a.dsk"));
        String b = abs(dir.resolve("b.dsk"));
        RecentFiles recent = RecentFiles.empty().add(a).add(b)
                // the same file reached through a "." segment
                .add(dir.resolve(".").resolve("a.dsk").toString());
        assertEquals(List.of(a, b), recent.paths());
    }

    @Test
    public void listIsCappedAtLimit(@TempDir Path dir) {
        RecentFiles recent = RecentFiles.empty();
        for (int i = 0; i < 12; i++) {
            recent = recent.add(abs(dir.resolve("disk" + i + ".dsk")));
        }
        assertEquals(RecentFiles.DEFAULT_LIMIT, recent.paths().size());
        assertEquals(abs(dir.resolve("disk11.dsk")), recent.paths().getFirst());
        assertEquals(abs(dir.resolve("disk4.dsk")), recent.paths().getLast());
    }

    @Test
    public void existingDropsMissingFiles(@TempDir Path dir) throws IOException {
        Path kept = Files.write(dir.resolve("kept.po"), new byte[] { 1 });
        Path folder = Files.createDirectory(dir.resolve("folder.dsk"));
        String missing = abs(dir.resolve("missing.dsk"));
        RecentFiles recent = RecentFiles.empty().add(missing).add(abs(folder)).add(abs(kept));
        assertEquals(List.of(abs(kept)), recent.existing().paths());
    }

    @Test
    public void removeForgetsOnePath(@TempDir Path dir) {
        String a = abs(dir.resolve("a.dsk"));
        String b = abs(dir.resolve("b.dsk"));
        assertEquals(List.of(a), RecentFiles.empty().add(a).add(b).remove(b).paths());
    }

    @Test
    public void survivesPreferencesRoundTrip(@TempDir Path dir) throws IOException {
        List<String> expected = new ArrayList<>();
        RecentFiles recent = RecentFiles.empty();
        for (int i = 0; i < 3; i++) {
            String path = abs(dir.resolve("disk " + i + ".dsk"));
            recent = recent.add(path);
            expected.addFirst(path);
        }
        // Stored as one text value and read back, as Settings stores it in Preferences.
        Properties written = new Properties();
        written.setProperty("recentFiles", recent.encode());
        StringWriter out = new StringWriter();
        written.store(out, null);
        Properties read = new Properties();
        read.load(new StringReader(out.toString()));
        RecentFiles restored = RecentFiles.decode(read.getProperty("recentFiles"), RecentFiles.DEFAULT_LIMIT);
        assertEquals(expected, restored.paths());
    }

    @Test
    public void blankOrMissingTextIsEmpty() {
        assertTrue(RecentFiles.decode(null, 8).paths().isEmpty());
        assertTrue(RecentFiles.decode("", 8).paths().isEmpty());
        assertTrue(RecentFiles.decode("\n \n", 8).paths().isEmpty());
    }
}
