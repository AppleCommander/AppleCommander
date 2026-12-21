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
import org.applecommander.os.nakedos.*;
import org.applecommander.source.Source;
import org.applecommander.source.Sources;
import org.applecommander.usage.SectorUsage;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class NakedOSTest implements NakedOSConstants {
    @Test
    public void testNakedOSExample() {
        final String fullPath = "src/test/resources/disks/Super-Mon-dev.dsk";
        Source source = Sources.create(fullPath).orElseThrow();
        FileStoreFactory.Context ctx = FileStores.inspect(source);
        assertFalse(ctx.fileStores.isEmpty());
        assertEquals(1, ctx.fileStores.size());
        FileStore fileStore = ctx.fileStores.getFirst();
        if (fileStore instanceof NakedOSFileStore nakedos) {
            NakedOSDirectory directory = nakedos.getRootDirectory();
            assertEquals(11, directory.getFiles().size());
            FileEntry fileEntry = directory.getFiles().getFirst();
            if (fileEntry instanceof NakedOSFileEntry file) {
                assertEquals(0x01, file.getFileNumber());
                assertEquals(4, file.getSectors());
                assertEquals("FHELLO", file.getName());
                assertEquals(0x1800, file.getAddress());
                DataBuffer data = file.getDataFork();
                assertNotNull(data);
                // "SUPER-MON"
                final byte[] marker = { (byte)0xC5, (byte)0xD2, (byte)0xAD, (byte)0xCD, (byte)0xCF, (byte)0xCE };
                Optional<Integer> found = data.scan(marker, 0);
                assertTrue(found.isPresent());
            }
            else {
                fail("Expecting a NakedOSFileEntry!");
            }
        }
        else {
            fail("Expecting a NakedOSDirectory!");
        }
    }

    @Test
    public void testCreateAndWrite() {
        // Create a disk
        NakedOSFileStore fileStore = FileStores.get(NakedOSFileStoreFactory.class).create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        assertNotNull(fileStore);

        // Get the root directory and verify there are no files
        NakedOSDirectory directory = fileStore.getRootDirectory();
        assertNotNull(directory);
        // We start with DF03 (FSYMTBL1) and DF04 (FSYMTBL2) no matter what.
        assertEquals(2, directory.getFiles().size());

        // Create and verify the first file.
        final byte[] textContents = "THIS IS A THE FILE DATA.".getBytes();
        final String firstFileName = "DF50";
        NakedOSFileEntry firstFile = createFile(directory, firstFileName, textContents);
        verifyFile(firstFile, firstFileName, 0x50, 1, textContents);

        // Create and verify a second file.
        final byte[] binaryContents = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10 };
        final String secondFileName = "DF51";
        NakedOSFileEntry secondFile = createFile(directory, secondFileName, binaryContents);
        verifyFile(secondFile, secondFileName, 0x51, 1, binaryContents);

        // Read back the first file entry from the directory and then delete it.
        assertEquals(4, directory.getFiles().size());
        NakedOSFileEntry firstFileEntry = (NakedOSFileEntry) directory.getFiles().getFirst();
        assertNotNull(firstFileEntry);
        directory.deleteFile(firstFileEntry);
        assertEquals(3, directory.getFiles().size());
    }

    public NakedOSFileEntry createFile(NakedOSDirectory directory, String fileName, byte[] dataFork) {
        NakedOSFileEntry fileEntry = directory.createFile(fileName);
        assertNotNull(fileEntry);
        fileEntry.setDataFork(DataBuffer.wrap(dataFork));
        return fileEntry;
    }

    public void verifyFile(NakedOSFileEntry fileEntry, String expectedFileName, int expectedFileNumber,
                           int expectedSectorCount, byte[] expectedDataFork) {
        assertEquals(expectedFileName, fileEntry.getName());
        assertEquals(expectedFileNumber, fileEntry.getFileNumber());
        assertEquals(expectedSectorCount, fileEntry.getSectors());
        byte[] actual = new byte[expectedDataFork.length];
        fileEntry.getDataFork().get(0, actual);
        assertArrayEquals(expectedDataFork, actual);
    }

    @Test
    public void fillDirectoryEntries() {
        // Create a disk
        NakedOSFileStore fileStore = FileStores.get(NakedOSFileStoreFactory.class).create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        assertNotNull(fileStore);

        // Get the root directory
        NakedOSDirectory directory = fileStore.getRootDirectory();
        assertNotNull(directory);

        // Generate small files until we've filled the directory. This should not generate an error.
        // Note that we subtract 1 because we have the "number of files" but the volume entry is also taking
        // up space. Note that this uses "special knowledge" of how the files get numbered.
        final int existingFileCount = directory.getFiles().size();
        final int maxDirectoryEntries = SECTOR_RESERVED - 0x20 + existingFileCount;
        final byte[] textContents = "THIS IS A THE FILE DATA.".getBytes();
        int fileNumber = 1;
        while (directory.getFiles().size() < maxDirectoryEntries) {
            String fileName = String.format("FILE%d", fileNumber++);
            NakedOSFileEntry x = createFile(directory, fileName, textContents);
            System.out.printf("DF%02X\n", x.getFileNumber());
        }
        assertEquals(maxDirectoryEntries, directory.getFiles().size());

        // Generate one more file, which should cause an exception
        assertThrows(DirectoryFullException.class, () -> {
            createFile(directory, "FAILED-FILE", textContents);
        });

        // And be certain we don't (accidentally) increment that number.
        assertEquals(maxDirectoryEntries, directory.getFiles().size());
    }

    @Test
    public void fillDisk() {
        // Create a disk
        NakedOSFileStore fileStore = FileStores.get(NakedOSFileStoreFactory.class).create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        assertNotNull(fileStore);

        // Get the root directory
        NakedOSDirectory directory = fileStore.getRootDirectory();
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
            createFile(directory, fileName, bigfile);
        }

        // Try to write a file that won't fit
        assertThrows(DiskFullException.class, () -> {
            createFile(directory, "FAILED-FILE", bigfile);
        });
    }
}
