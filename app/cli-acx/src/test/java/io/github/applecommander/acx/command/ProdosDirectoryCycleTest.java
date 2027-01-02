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
import com.webcodepro.applecommander.storage.os.prodos.ProdosDirectoryEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import io.github.applecommander.acx.Main;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A damaged or hostile ProDOS image can point a folder back at one of its own parents. Walking
 * the folders must then stop instead of going round forever.
 */
public class ProdosDirectoryCycleTest {
    private static final Duration LIMIT = Duration.ofSeconds(30);

    @TempDir
    Path work;

    /** SUB points back at the volume directory (block 2). */
    @Test
    public void folderPointingAtVolumeDirectoryEnds() throws IOException, DiskException {
        Path image = prodosWithSub();
        pointSubAt(image, 2);

        String listing = assertTimeoutPreemptively(LIMIT, () -> list(image));
        assertTrue(listing.contains("HELLO"), listing);
    }

    /** SUB/INNER points back at SUB's own directory block. */
    @Test
    public void folderPointingAtItsParentEnds() throws IOException, DiskException {
        Path image = prodosWithSub();
        assertEquals(0, run("mkdir", "-d", image.toString(), "SUB/INNER"));
        int subBlock = ((ProdosFileEntry) find(open(image).getFiles(), "SUB")).getKeyPointer();
        pointAt(image, subBlock, "SUB", "INNER");

        assertTimeoutPreemptively(LIMIT, () -> list(image));
    }

    @Test
    public void exportOfCyclicFoldersEnds() throws IOException, DiskException {
        Path image = prodosWithSub();
        pointSubAt(image, 2);
        Path out = Files.createDirectories(work.resolve("out"));

        assertTimeoutPreemptively(LIMIT, () -> run("export", "-d", image.toString(), "-o", out.toString()));

        try (Stream<Path> files = Files.walk(out)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("HELLO")));
        }
    }

    private Path prodosWithSub() throws IOException {
        Path image = work.resolve("prodos.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "140K", "-n", "TEST"));
        assertEquals(0, run("mkdir", "-d", image.toString(), "SUB"));
        Path text = work.resolve("hello.txt");
        Files.writeString(text, "HELLO, WORLD\n", StandardCharsets.US_ASCII);
        assertEquals(0, run("import", "-d", image.toString(), "--text", "--name", "HELLO", text.toString()));
        return image;
    }
    private static void pointSubAt(Path image, int block) throws IOException, DiskException {
        pointAt(image, block, "SUB");
    }
    /** Change the key pointer of the folder at {@code path} to {@code block}. */
    private static void pointAt(Path image, int block, String... path) throws IOException, DiskException {
        FormattedDisk disk = open(image);
        List<FileEntry> files = disk.getFiles();
        for (int i = 0; i < path.length - 1; i++) {
            files = ((DirectoryEntry) find(files, path[i])).getFiles();
        }
        FileEntry entry = find(files, path[path.length - 1]);
        assertInstanceOf(ProdosDirectoryEntry.class, entry);
        ((ProdosFileEntry) entry).setKeyPointer(block);
        disk.save();
    }
    private static FileEntry find(List<FileEntry> entries, String name) {
        return entries.stream().filter(e -> name.equalsIgnoreCase(e.getFilename())).findFirst().orElseThrow();
    }
    private static String list(Path image) {
        StringWriter text = new StringWriter();
        CommandLine cmd = new CommandLine(new Main());
        cmd.setOut(new PrintWriter(text));
        PrintStreamCapture capture = new PrintStreamCapture();
        try {
            cmd.execute("ls", "-r", "-d", image.toString());
        } finally {
            capture.close();
        }
        return text + capture.text();
    }
    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }
    private static FormattedDisk open(Path path) {
        Source source = Sources.create(path.toFile()).orElseThrow();
        return Disks.inspect(source).disks.getFirst();
    }

    /** {@code acx ls} prints to System.out; capture it for the duration of one command. */
    private static final class PrintStreamCapture implements AutoCloseable {
        private final java.io.PrintStream original = System.out;
        private final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();

        PrintStreamCapture() {
            System.setOut(new java.io.PrintStream(bytes, true, StandardCharsets.UTF_8));
        }
        String text() {
            return bytes.toString(StandardCharsets.UTF_8);
        }
        @Override
        public void close() {
            System.setOut(original);
        }
    }
}
