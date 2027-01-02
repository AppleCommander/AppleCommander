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
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code acx export -o DIR} names host files after disk entries. A name or folder on the disk
 * must never place a file outside DIR, whatever characters it holds.
 */
public class ExportNamesStayInOutputFolderTest {
    @TempDir
    Path work;

    /** DOS 3.3 allows "/" and "." in a name, so "../../ESCAPE" is a legal DOS file name. */
    @Test
    public void dosNameWithParentStepsStaysInOutput() throws IOException {
        Path image = dosWithFile("../../ESCAPE");
        Path out = Files.createDirectories(work.resolve("a/b/out"));

        assertEquals(0, run("export", "-d", image.toString(), "-o", out.toString()));

        assertEquals(List.of(), filesOutside(out, image));
        assertEquals(1, filesUnder(out).size());
    }

    @Test
    public void dosNameWithBackslashStepsStaysInOutput() throws IOException {
        Path image = dosWithFile("..\\..\\ESCAPE");
        Path out = Files.createDirectories(work.resolve("a/b/out"));

        assertEquals(0, run("export", "-d", image.toString(), "-o", out.toString()));

        assertEquals(List.of(), filesOutside(out, image));
        assertEquals(1, filesUnder(out).size());
    }

    /** A damaged or hostile ProDOS image can name a folder "..". */
    @Test
    public void prodosFolderNamedParentStaysInOutput() throws IOException, DiskException {
        Path image = prodosWithFileIn("SUB");
        rename(image, "SUB", "..");
        Path out = Files.createDirectories(work.resolve("a/b/out"));

        assertEquals(0, run("export", "-d", image.toString(), "-o", out.toString()));

        assertEquals(List.of(), filesOutside(out, image));
        assertEquals(1, filesUnder(out).size());
    }

    /** Folders on the disk become folders on the host: A/B/HELLO is written as out/A/B/HELLO.txt. */
    @Test
    public void nestedFoldersBecomeNestedHostFolders() throws IOException {
        Path image = prodosWithFileIn("A", "A/B");
        Path out = Files.createDirectories(work.resolve("out"));

        assertEquals(0, run("export", "-d", image.toString(), "-o", out.toString()));

        assertTrue(Files.isRegularFile(out.resolve("A").resolve("B").resolve("HELLO.txt")),
                () -> "written: " + filesUnder(out));
    }

    private Path dosWithFile(String name) throws IOException {
        Path image = work.resolve("dos.dsk");
        assertEquals(0, run("create", "-d", image.toString(), "--dos"));
        assertEquals(0, run("import", "-d", image.toString(), "--text", "--name", name, text().toString()));
        return image;
    }
    private Path prodosWithFileIn(String... folders) throws IOException {
        Path image = work.resolve("prodos.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "800K", "-n", "TEST"));
        for (String folder : folders) {
            assertEquals(0, run("mkdir", "-d", image.toString(), folder));
        }
        String last = folders[folders.length - 1];
        assertEquals(0, run("import", "-d", image.toString(), "--text", "--dir", last, "--name", "HELLO",
                text().toString()));
        return image;
    }
    private Path text() throws IOException {
        Path text = work.resolve("hello.txt");
        Files.writeString(text, "HELLO, WORLD\n", StandardCharsets.US_ASCII);
        return text;
    }
    private static void rename(Path image, String from, String to) throws IOException, DiskException {
        Source source = Sources.create(image.toFile()).orElseThrow();
        FormattedDisk disk = Disks.inspect(source).disks.getFirst();
        FileEntry entry = disk.getFiles().stream()
                .filter(e -> e instanceof DirectoryEntry && from.equals(e.getFilename()))
                .findFirst().orElseThrow();
        entry.setFilename(to);
        disk.save();
    }
    /** Every regular file in the work folder that is neither in {@code out} nor one of the inputs. */
    private List<Path> filesOutside(Path out, Path image) {
        try (Stream<Path> files = Files.walk(work)) {
            return files.filter(Files::isRegularFile)
                    .filter(p -> !p.startsWith(out))
                    .filter(p -> !p.equals(image) && !p.equals(work.resolve("hello.txt")))
                    .toList();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
    private static List<Path> filesUnder(Path out) {
        try (Stream<Path> files = Files.walk(out)) {
            return files.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }
}
