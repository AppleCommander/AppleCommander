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
package org.applecommander.os;

import org.applecommander.device.TrackSectorDevice;
import org.applecommander.exception.DirectoryFullException;
import org.applecommander.exception.DiskFullException;
import org.applecommander.filestore.*;
import org.applecommander.os.gamedos.*;
import org.applecommander.source.Source;
import org.applecommander.source.Sources;
import org.applecommander.usage.SectorUsage;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class GameDOSTest implements GameDOSConstants {
    @Test
    public void testGameDOSExample() {
        final String fullPath = "src/test/resources/disks/gamedos-example.dsk";
        Source source = Sources.create(fullPath).orElseThrow();
        FileStoreFactory.Context ctx = FileStores.inspect(source);
        assertFalse(ctx.fileStores.isEmpty());
        assertEquals(1, ctx.fileStores.size());
        FileStore fileStore = ctx.fileStores.getFirst();
        if (fileStore instanceof GameDOSFileStore gamedos) {
            assertEquals("GAMEDOS V0.8", gamedos.getLabel());
            GameDOSDirectory directory = gamedos.getRootDirectory();
            assertEquals(1, directory.getFiles().size());
            FileEntry fileEntry = directory.getFiles().getFirst();
            if (fileEntry instanceof GameDOSFileEntry file) {
                assertEquals("T", file.getFiletype());
                assertEquals("Test Text File", file.getName());
                assertEquals(1, file.getFirstTrack());
                assertEquals(0, file.getFirstSector());
                assertEquals(2, file.getSectorCount());
                DataBuffer data = file.getDataFork();
                assertNotNull(data);
                Optional<Integer> found = data.scan("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".getBytes(StandardCharsets.UTF_8), 0);
                assertTrue(found.isPresent());
            }
            else {
                fail("Expecting a GameDOSFileEntry!");
            }
        }
        else {
            fail("Expecting a GameDOSFileStore!");
        }
    }

    @Test
    public void testCreateAndWrite() {
        // Create a disk
        GameDOSFileStore fileStore = FileStores.get(GameDOSFileStoreFactory.class).create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        assertNotNull(fileStore);

        // Get the root directory and verify there are no files
        GameDOSDirectory directory = fileStore.getRootDirectory();
        assertNotNull(directory);
        assertEquals(0, directory.getFiles().size());

        // Create and verify the first file.
        final byte[] textContents = "THIS IS A THE FILE DATA.".getBytes();
        final String firstFileName = "This is the FIRST file.";
        GameDOSFileEntry firstFile = createFile(directory, firstFileName, "T", textContents);
        verifyFile(firstFile, firstFileName, "T", 1, 0, 1, textContents);

        // Create and verify a second file.
        final byte[] binaryContents = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10 };
        final String secondFileName = "This is the SECOND file.";
        GameDOSFileEntry secondFile = createFile(directory, secondFileName, "B", binaryContents);
        verifyFile(secondFile, secondFileName, "B", 1, 1, 1, binaryContents);

        // Read back the first file entry from the directory and then delete it.
        assertEquals(2, directory.getFiles().size());
        GameDOSFileEntry firstFileEntry = (GameDOSFileEntry) directory.getFiles().getFirst();
        assertNotNull(firstFileEntry);
        directory.deleteFile(firstFileEntry);
        assertEquals(1, directory.getFiles().size());

        // Finally, create a 3rd file and expect it to be placed where the FIRST file was.
        final byte[] thirdFile = "THIS IS THE THIRD FILE.".getBytes();
        final String thirdFileName = "This is the THIRD file.";
        GameDOSFileEntry thirdFileEntry = createFile(directory, thirdFileName, "T", thirdFile);
        verifyFile(thirdFileEntry, thirdFileName, "T", 1, 0, 1, thirdFile);
    }

    public GameDOSFileEntry createFile(GameDOSDirectory directory, String fileName, String fileType, byte[] dataFork) {
        GameDOSFileEntry fileEntry = directory.createFile(fileName);
        assertNotNull(fileEntry);
        fileEntry.setFiletype(fileType);
        fileEntry.setDataFork(DataBuffer.wrap(dataFork));
        return fileEntry;
    }

    public void verifyFile(GameDOSFileEntry fileEntry, String expectedFileName, String expectedFileType,
                           int expectedFirstTrack, int expectedFirstSector, int expectedSectorCount, byte[] expectedDataFork) {
        assertEquals(expectedFileName, fileEntry.getName());
        assertEquals(expectedFileType, fileEntry.getFiletype());
        assertEquals(expectedFirstTrack, fileEntry.getFirstTrack());
        assertEquals(expectedFirstSector, fileEntry.getFirstSector());
        assertEquals(expectedSectorCount, fileEntry.getSectorCount());
        byte[] actual = new byte[expectedDataFork.length];
        fileEntry.getDataFork().get(0, actual);
        assertArrayEquals(expectedDataFork, actual);
    }

    @Test
    public void fillDirectoryEntries() {
        // Create a disk
        GameDOSFileStore fileStore = FileStores.get(GameDOSFileStoreFactory.class).create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        assertNotNull(fileStore);

        // Get the root directory
        GameDOSDirectory directory = fileStore.getRootDirectory();
        assertNotNull(directory);

        // Generate small files until we've filled the directory. This should not generate an error.
        // Note that we subtract 1 because we have the "number of files" but the volume entry is also taking
        // up space.
        final int maxDirectoryEntries = DIRECTORY_SIZE * TrackSectorDevice.SECTOR_SIZE / ENTRY_SIZE;
        final byte[] textContents = "THIS IS A THE FILE DATA.".getBytes();
        int fileNumber = 1;
        while (directory.getFiles().size() < maxDirectoryEntries) {
            String fileName = String.format("FILE%d", fileNumber++);
            createFile(directory, fileName, "TEXT", textContents);
        }
        assertEquals(maxDirectoryEntries, directory.getFiles().size());

        // Generate one more file, which should cause an exception
        assertThrows(DirectoryFullException.class, () -> {
            createFile(directory, "FAILED-FILE", "TEXT", textContents);
        });

        // And be certain we don't (accidentally) increment that number.
        assertEquals(maxDirectoryEntries, directory.getFiles().size());
    }

    @Test
    public void fillDisk() {
        // Create a disk
        GameDOSFileStore fileStore = FileStores.get(GameDOSFileStoreFactory.class).create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        assertNotNull(fileStore);

        // Get the root directory
        GameDOSDirectory directory = fileStore.getRootDirectory();
        assertNotNull(directory);

        // Get some useful stuff
        TrackSectorDevice device = fileStore.get(TrackSectorDevice.class).orElseThrow();
        SectorUsage usage = fileStore.get(SectorUsage.class).orElseThrow();

        // Generate a bunch of large files until we fill the disk
        final byte[] bigfile = new byte[16000];
        final int expectedBlocks = device.calculateRequiredSectors(bigfile.length);

        // Proceed to fill the disk
        int fileNumber = 1;
        while (usage.getFree() >= expectedBlocks) {
            String fileName = String.format("FILE%d", fileNumber++);
            createFile(directory, fileName, "DATA", bigfile);
        }

        // Try to write a file that won't fit
        assertThrows(DiskFullException.class, () -> {
            createFile(directory, "FAILED-FILE", "DATA", bigfile);
        });
    }
}
