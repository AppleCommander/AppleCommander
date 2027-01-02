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
package com.webcodepro.applecommander.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class UserPreferencesTest {
    @Test
    public void saveAndLoadRoundTrip(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("AppleCommander.preferences");
        UserPreferences saved = new UserPreferences();
        saved.setExportDirectory("/export/here");
        saved.setSavedWindowWidth(640);
        saved.setCenterWindow(true);
        saved.save(file);

        UserPreferences loaded = new UserPreferences();
        loaded.load(file);
        assertEquals("/export/here", loaded.getExportDirectory());
        assertEquals(640, loaded.getSavedWindowWidth());
        assertTrue(loaded.getCenterWindow());
    }

    @Test
    public void saveReleasesTheFile(@TempDir Path directory) throws IOException {
        // On Windows an unclosed stream would keep the file from being deleted.
        Path file = directory.resolve("AppleCommander.preferences");
        new UserPreferences().save(file);
        Files.delete(file);
        assertFalse(Files.exists(file));
    }

    @Test
    public void loadOfMissingFileIsEmpty(@TempDir Path directory) throws IOException {
        UserPreferences preferences = new UserPreferences();
        preferences.load(directory.resolve("missing.preferences"));
        assertEquals(0, preferences.getSavedWindowWidth());
    }

    @Test
    public void saveFailureIsReported(@TempDir Path directory) {
        Path file = directory.resolve("no-such-folder").resolve("AppleCommander.preferences");
        assertThrows(IOException.class, () -> new UserPreferences().save(file));
    }
}
