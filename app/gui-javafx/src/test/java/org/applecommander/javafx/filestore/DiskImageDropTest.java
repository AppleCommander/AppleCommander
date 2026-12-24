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

import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.hint.Hint;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class DiskImageDropTest {
    /// Write a blank, freshly formatted 140K ProDOS disk image.
    private static File writeProdosImage(Path path, String volumeName) throws IOException {
        Source source = DataBufferSource.create(140 * 1024, path.getFileName().toString())
                .hints(Hint.PRODOS_BLOCK_ORDER).get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk.create(path.getFileName().toString(), volumeName, device);
        return Files.write(path, source.readAllBytes().asBytes()).toFile();
    }

    @Test
    public void recognizedImageOpens(@TempDir Path dir) throws IOException {
        File image = writeProdosImage(dir.resolve("blank.po"), "DROPPED");
        DiskImageDrop.Result result = DiskImageDrop.inspect(List.of(image));
        assertFalse(result.hasProblems(), () -> "unexpected: " + result);
        assertEquals(1, result.opened().size());
        assertEquals(image, result.opened().getFirst().file());
        assertFalse(result.opened().getFirst().fileStores().isEmpty());
    }

    @Test
    public void imageIsRecognizedByContentNotName(@TempDir Path dir) throws IOException {
        // A disk image with a misleading name still opens; a text file named .dsk does not.
        File image = writeProdosImage(dir.resolve("image.txt"), "RENAMED");
        File text = Files.writeString(dir.resolve("notes.dsk"), "Not a disk image.\n").toFile();
        DiskImageDrop.Result result = DiskImageDrop.inspect(List.of(image, text));
        assertEquals(List.of(image), result.opened().stream().map(DiskImageDrop.Opened::file).toList());
        assertEquals(List.of(text), result.unrecognized());
    }

    @Test
    public void mixedDropSortsEachFileInOrder(@TempDir Path dir) throws IOException {
        File first = writeProdosImage(dir.resolve("first.po"), "FIRST");
        File text = Files.writeString(dir.resolve("notes.txt"), "Not a disk image.\n").toFile();
        File missing = dir.resolve("missing.dsk").toFile();
        File second = writeProdosImage(dir.resolve("second.po"), "SECOND");
        DiskImageDrop.Result result = DiskImageDrop.inspect(List.of(first, text, missing, second));
        assertTrue(result.hasProblems());
        assertEquals(List.of(first, second), result.opened().stream().map(DiskImageDrop.Opened::file).toList());
        assertEquals(List.of(text), result.unrecognized());
        assertEquals(List.of(missing), result.unreadable().stream().map(DiskImageDrop.Unreadable::file).toList());
    }

    @Test
    public void folderDoesNotOpen(@TempDir Path dir) throws IOException {
        File folder = Files.createDirectory(dir.resolve("folder.po")).toFile();
        DiskImageDrop.Result result = DiskImageDrop.inspect(List.of(folder));
        assertTrue(result.opened().isEmpty());
        assertTrue(result.hasProblems());
    }

    @Test
    public void dropCursorNeedsARegularFile(@TempDir Path dir) throws IOException {
        File folder = Files.createDirectory(dir.resolve("folder")).toFile();
        File file = Files.write(dir.resolve("any.bin"), new byte[] { 1 }).toFile();
        assertFalse(DiskImageDrop.hasCandidates(null));
        assertFalse(DiskImageDrop.hasCandidates(List.of()));
        assertFalse(DiskImageDrop.hasCandidates(List.of(folder, dir.resolve("missing").toFile())));
        assertTrue(DiskImageDrop.hasCandidates(List.of(folder, file)));
    }
}
