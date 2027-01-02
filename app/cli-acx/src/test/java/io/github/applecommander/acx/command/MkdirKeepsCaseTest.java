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
package io.github.applecommander.acx.command;

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.DiskException;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import io.github.applecommander.acx.Main;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** {@code acx mkdir} keeps the case of a ProDOS folder name, as GS/OS does. */
public class MkdirKeepsCaseTest {
    @TempDir
    Path work;

    @Test
    public void foldersKeepTheirCase() throws DiskException {
        Path image = prodos();

        assertEquals(0, run("mkdir", "-d", image.toString(), "-p", "Apps/Demo.Files"));

        FormattedDisk disk = open(image);
        DirectoryEntry apps = folder(disk.getFiles(), "Apps");
        assertNotNull(folder(apps.getFiles(), "Demo.Files"));
    }

    @Test
    public void existingFolderIsFoundInAnyCase() throws DiskException {
        Path image = prodos();
        assertEquals(0, run("mkdir", "-d", image.toString(), "Apps"));

        assertEquals(0, run("mkdir", "-d", image.toString(), "APPS/Sub"));

        List<FileEntry> top = open(image).getFiles().stream().filter(e -> !e.isDeleted()).toList();
        assertEquals(1, top.size(), "no second Apps folder");
        assertNotNull(folder(((DirectoryEntry) top.getFirst()).getFiles(), "Sub"));
    }

    @Test
    public void invalidNameIsStillCleaned() throws DiskException {
        Path image = prodos();

        assertEquals(0, run("mkdir", "-d", image.toString(), "my folder"));

        assertNotNull(folder(open(image).getFiles(), "MY.FOLDER"));
    }

    private Path prodos() {
        Path image = work.resolve("new.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "800K", "-n", "TEST"));
        return image;
    }
    private static DirectoryEntry folder(List<FileEntry> entries, String exactName) {
        return entries.stream()
                .filter(e -> !e.isDeleted() && e.isDirectory() && exactName.equals(e.getFilename()))
                .map(DirectoryEntry.class::cast).findFirst().orElse(null);
    }
    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }
    private static FormattedDisk open(Path path) {
        return Disks.inspect(Sources.create(path.toFile()).orElseThrow()).disks.getFirst();
    }
}
