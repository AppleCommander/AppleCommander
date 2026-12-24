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
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code acx import --name SUB/FILE} on a disk with folders puts FILE in SUB, as the slash
 * says, instead of writing a main-directory entry named "SUB/FILE" that listings hide.
 */
public class ImportNameWithFolderTest {
    @TempDir
    Path work;

    @Test
    public void nameWithFolderGoesIntoThatFolder() throws IOException, DiskException {
        Path image = prodosWithFolders("SUB");

        assertEquals(0, run("import", "-d", image.toString(), "--text", "--name", "SUB/HELLO", text().toString()));

        FormattedDisk disk = open(image);
        assertNoSlashNames(disk.getFiles());
        FileEntry hello = find(folder(disk.getFiles(), "SUB").getFiles(), "HELLO");
        assertNotNull(hello, "SUB/HELLO");
        assertEquals("TXT", hello.getFiletype());
    }

    @Test
    public void nameWithFolderAddsToDir() throws IOException, DiskException {
        Path image = prodosWithFolders("A", "A/B");

        assertEquals(0, run("import", "-d", image.toString(), "--text", "--dir", "A", "--name", "B/HELLO",
                text().toString()));

        FormattedDisk disk = open(image);
        DirectoryEntry b = folder(folder(disk.getFiles(), "A").getFiles(), "B");
        assertNotNull(find(b.getFiles(), "HELLO"), "A/B/HELLO");
        assertNoSlashNames(disk.getFiles());
    }

    @Test
    public void missingFolderIsAnErrorAndWritesNothing() throws IOException, DiskException {
        Path image = prodosWithFolders();
        byte[] before = Files.readAllBytes(image);

        assertNotEquals(0, run("import", "-d", image.toString(), "--text", "--name", "NOPE/HELLO",
                text().toString()));

        assertArrayEquals(before, Files.readAllBytes(image));
    }

    /** DOS 3.3 has no folders and allows a slash in a name, so the name is kept whole. */
    @Test
    public void dosKeepsSlashInName() throws IOException, DiskException {
        Path image = work.resolve("dos.dsk");
        assertEquals(0, run("create", "-d", image.toString(), "--dos"));

        assertEquals(0, run("import", "-d", image.toString(), "--text", "--name", "A/B", text().toString()));

        assertNotNull(find(open(image).getFiles(), "A/B"));
    }

    private Path prodosWithFolders(String... folders) throws IOException {
        Path image = work.resolve("prodos.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "800K", "-n", "TEST"));
        for (String folder : folders) {
            assertEquals(0, run("mkdir", "-d", image.toString(), folder));
        }
        return image;
    }
    private Path text() throws IOException {
        Path text = work.resolve("hello.txt");
        Files.writeString(text, "HELLO, WORLD\n", StandardCharsets.US_ASCII);
        return text;
    }
    private static void assertNoSlashNames(List<FileEntry> entries) throws DiskException {
        for (FileEntry entry : entries) {
            assertFalse(entry.getFilename().contains("/"), "entry named " + entry.getFilename());
            if (entry.isDirectory()) {
                assertNoSlashNames(((DirectoryEntry) entry).getFiles());
            }
        }
    }
    private static DirectoryEntry folder(List<FileEntry> entries, String name) {
        FileEntry entry = find(entries, name);
        assertNotNull(entry, name);
        assertTrue(entry.isDirectory(), name);
        return (DirectoryEntry) entry;
    }
    private static FileEntry find(List<FileEntry> entries, String name) {
        return entries.stream().filter(e -> !e.isDeleted() && name.equalsIgnoreCase(e.getFilename().trim()))
                .findFirst().orElse(null);
    }
    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }
    private static FormattedDisk open(Path path) {
        Source source = Sources.create(path.toFile()).orElseThrow();
        return Disks.inspect(source).disks.getFirst();
    }
}
