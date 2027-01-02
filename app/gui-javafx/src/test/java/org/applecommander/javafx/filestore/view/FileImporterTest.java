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
package org.applecommander.javafx.filestore.view;

import org.applecommander.transfer.ProdosAttributes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class FileImporterTest {
    private static final FileImporter.Options OPTIONS = new FileImporter.Options(true, true);

    private static List<File> createFiles(Path directory, int count) throws IOException {
        List<File> files = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            files.add(Files.write(directory.resolve("FILE" + i + ".bin"), new byte[] { (byte) i }).toFile());
        }
        return files;
    }

    @Test
    public void importsEveryFileAndReportsProgressEachTime(@TempDir Path directory) throws IOException {
        List<File> files = createFiles(directory, 5);
        List<ProdosAttributes> created = new ArrayList<>();
        List<Integer> progress = new ArrayList<>();
        FileImporter.Result result = new FileImporter(OPTIONS).importFiles(files, created::add,
                () -> false, (imported, total, _) -> {
                    assertEquals(5, total);
                    progress.add(imported);
                });
        assertEquals(5, result.imported());
        assertEquals(5, result.total());
        assertFalse(result.cancelled());
        assertFalse(result.failed());
        assertEquals(5, created.size());
        assertEquals(List.of(1, 2, 3, 4, 5), progress);
        assertEquals("FILE0.bin", created.getFirst().name());
    }

    @Test
    public void cancelAfterTwoFilesImportsExactlyTwo(@TempDir Path directory) throws IOException {
        List<File> files = createFiles(directory, 5);
        List<ProdosAttributes> created = new ArrayList<>();
        FileImporter.Result result = new FileImporter(OPTIONS).importFiles(files, created::add,
                () -> created.size() >= 2, (_, _, _) -> {});
        assertTrue(result.cancelled());
        assertFalse(result.failed());
        assertEquals(2, result.imported());
        assertEquals(5, result.total());
        assertEquals(2, created.size());
    }

    @Test
    public void cancelBeforeStartImportsNothing(@TempDir Path directory) throws IOException {
        List<File> files = createFiles(directory, 3);
        List<ProdosAttributes> created = new ArrayList<>();
        FileImporter.Result result = new FileImporter(OPTIONS).importFiles(files, created::add,
                () -> true, (_, _, _) -> fail("no progress expected"));
        assertTrue(result.cancelled());
        assertEquals(0, result.imported());
        assertTrue(created.isEmpty());
    }

    @Test
    public void errorStopsTheImportAndKeepsEarlierFiles(@TempDir Path directory) throws IOException {
        List<File> files = createFiles(directory, 4);
        // The third file disappears before it is read.
        Files.delete(files.get(2).toPath());
        List<ProdosAttributes> created = new ArrayList<>();
        List<Integer> progress = new ArrayList<>();
        FileImporter.Result result = new FileImporter(OPTIONS).importFiles(files, created::add,
                () -> false, (imported, _, _) -> progress.add(imported));
        assertTrue(result.failed());
        assertFalse(result.cancelled());
        assertEquals(2, result.imported());
        assertEquals(files.get(2), result.failedFile());
        assertNotNull(result.error());
        assertEquals(2, created.size());
        assertEquals(List.of(1, 2), progress);
    }

    @Test
    public void targetErrorIsReported(@TempDir Path directory) throws IOException {
        List<File> files = createFiles(directory, 2);
        FileImporter.Result result = new FileImporter(OPTIONS).importFiles(files, _ -> {
            throw new IllegalStateException("disk full");
        }, () -> false, (_, _, _) -> {});
        assertTrue(result.failed());
        assertEquals(0, result.imported());
        assertEquals(files.getFirst(), result.failedFile());
        assertEquals("disk full", result.error().getMessage());
    }

    @Test
    public void applesoftIsTokenizedWhenEnabled(@TempDir Path directory) throws IOException {
        File source = Files.writeString(directory.resolve("HELLO.bas"), "10 PRINT \"HELLO\"\n").toFile();
        ProdosAttributes tokenized = new FileImporter(new FileImporter.Options(false, true)).toProdosAttributes(source);
        assertEquals("HELLO", tokenized.name());
        assertEquals(0xfc, tokenized.fileType());

        ProdosAttributes plain = new FileImporter(new FileImporter.Options(false, false)).toProdosAttributes(source);
        assertEquals("HELLO.bas", plain.name());
        assertEquals(0x06, plain.fileType());
    }
}
