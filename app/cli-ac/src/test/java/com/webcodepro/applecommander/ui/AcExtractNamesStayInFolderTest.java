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

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskException;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.applecommander.device.SectorOrder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code ac -x IMAGE DIR} names host files after disk entries. A name or folder on the disk
 * must never place a file outside DIR.
 */
public class AcExtractNamesStayInFolderTest {
    @TempDir
    Path work;

    @Test
    public void dosNameWithParentStepsStaysInFolder() throws IOException, DiskException {
        Path image = work.resolve("dos.dsk");
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, image.toString()).get();
        FormattedDisk disk = DosFormatDisk.create(image.toString(),
                new OrderedTrackSectorDevice(source, SectorOrder.DOS))[0];
        addText(disk.createFile(), "../../ESCAPE", "T");
        Files.write(image, source.readAllBytes().asBytes());
        Path out = Files.createDirectories(work.resolve("a/b/out"));

        ac.getFiles(image.toString(), out.toString());

        assertEquals(List.of(), filesOutside(out, image));
        assertEquals(1, filesUnder(out).size());
    }

    @Test
    public void prodosFolderNamedParentStaysInFolder() throws IOException, DiskException {
        Path image = work.resolve("prodos.po");
        Source source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, image.toString()).get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        FormattedDisk disk = ProdosFormatDisk.create(image.toString(), "TEST", device)[0];
        DirectoryEntry sub = disk.createDirectory("SUB");
        addText(sub.createFile(), "HELLO", "TXT");
        ((FileEntry) sub).setFilename("..");
        Files.write(image, source.readAllBytes().asBytes());
        Path out = Files.createDirectories(work.resolve("a/b/out"));

        ac.getFiles(image.toString(), out.toString());

        assertEquals(List.of(), filesOutside(out, image));
        assertEquals(1, filesUnder(out).size());
    }

    private static void addText(FileEntry entry, String name, String type) throws DiskException {
        entry.setFilename(name);
        entry.setFiletype(type);
        entry.setFileData("HELLO, WORLD\r".getBytes(StandardCharsets.US_ASCII));
    }
    private List<Path> filesOutside(Path out, Path image) throws IOException {
        try (Stream<Path> files = Files.walk(work)) {
            return files.filter(Files::isRegularFile)
                    .filter(p -> !p.startsWith(out) && !p.equals(image))
                    .toList();
        }
    }
    private static List<Path> filesUnder(Path out) throws IOException {
        try (Stream<Path> files = Files.walk(out)) {
            return files.filter(Files::isRegularFile).toList();
        }
    }
}
