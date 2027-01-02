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
package com.webcodepro.applecommander.storage.os.prodos;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.util.AppleUtil;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.exception.InvalidFormatException;
import org.applecommander.os.DiskCheck;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ProDOS file entries in damaged or hostile images can hold a storage type ProDOS does not
 * define, or point their key, index or data blocks outside the volume. Such entries are still
 * listed and say what is damaged; reading them fails with that description instead of an
 * AssertionError or ArrayIndexOutOfBoundsException, and deleting them finishes.
 */
public class ProdosDamagedFileEntryTest {
    private static final Duration LIMIT = Duration.ofSeconds(10);
    /** Well past the end of a 140K (280 block) volume. */
    private static final int OUTSIDE = 0x1234;

    private BlockDevice device;

    private ProdosFormatDisk newDisk(int size) {
        Source source = DataBufferSource.create(size, "damaged").get();
        device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        return ProdosFormatDisk.create("damaged.po", "DAMAGED", device)[0];
    }

    private static byte[] pattern(int length, int seed) {
        byte[] data = new byte[length];
        for (int i=0; i<length; i++) {
            data[i] = (byte)(i * 7 + seed + (i >> 9));
        }
        return data;
    }

    private static ProdosFileEntry addFile(ProdosFormatDisk disk, String name, byte[] data) throws Exception {
        ProdosFileEntry file = disk.createFile();
        file.setFilename(name);
        file.setFiletype("BIN");
        file.setFileData(data);
        return file;
    }

    /** Change entry {@code index} of an index block to point at {@code block}. */
    private static void pointIndexEntry(ProdosFormatDisk disk, int indexBlock, int index, int block) {
        byte[] data = disk.readBlock(indexBlock);
        data[index] = (byte) (block & 0xff);
        data[index + 0x100] = (byte) (block >> 8);
        disk.writeBlock(indexBlock, data);
    }

    /** The entry as a fresh directory listing sees it. */
    private static ProdosFileEntry listed(ProdosFormatDisk disk, String name) throws Exception {
        List<FileEntry> files = disk.getFiles();
        return (ProdosFileEntry) files.stream()
                .filter(f -> name.equals(f.getFilename()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(name + " is not listed"));
    }

    private static void assertDamaged(ProdosFileEntry entry, String expected) {
        Optional<String> damage = entry.getDamage();
        assertTrue(damage.isPresent(), entry.getFilename() + " should be reported as damaged");
        assertTrue(damage.get().contains(expected), damage.get());
        InvalidFormatException e = assertThrows(InvalidFormatException.class, entry::getFileData);
        assertTrue(e.getMessage().contains(entry.getFilename()), e.getMessage());
        assertTrue(e.getMessage().contains(expected), e.getMessage());
    }

    @Test
    public void seedlingKeyBlockOutsideTheVolume() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        addFile(disk, "SEEDLING", pattern(100, 1)).setKeyPointer(OUTSIDE);

        assertDamaged(listed(disk, "SEEDLING"), "key block 4660 is outside the volume (280 blocks)");
    }

    @Test
    public void saplingIndexBlockOutsideTheVolume() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        addFile(disk, "SAPLING", pattern(2000, 2)).setKeyPointer(OUTSIDE);

        assertDamaged(listed(disk, "SAPLING"), "key block 4660");
    }

    @Test
    public void saplingDataBlockOutsideTheVolume() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        ProdosFileEntry file = addFile(disk, "SAPLING", pattern(2000, 3));
        pointIndexEntry(disk, file.getKeyPointer(), 1, OUTSIDE);

        assertDamaged(listed(disk, "SAPLING"), "points to data block 4660");
    }

    @Test
    public void treeIndexAndDataBlocksOutsideTheVolume() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_800KB_DISK);
        ProdosFileEntry file = addFile(disk, "TREE", pattern(140_000, 4));
        assertTrue(file.isTreeFile());
        int masterIndexBlock = file.getKeyPointer();
        byte[] master = disk.readBlock(masterIndexBlock);
        int secondIndexBlock = AppleUtil.getWordValue(master[1], master[0x101]);

        pointIndexEntry(disk, secondIndexBlock, 5, 0xfff0);
        assertDamaged(listed(disk, "TREE"), "points to data block 65520");

        pointIndexEntry(disk, masterIndexBlock, 1, 0xfff1);
        assertDamaged(listed(disk, "TREE"), "points to index block 65521");
    }

    @Test
    public void storageTypeThatProdosDoesNotDefine() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        addFile(disk, "ODDTYPE", pattern(100, 5)).setStorageType(0x07);

        assertDamaged(listed(disk, "ODDTYPE"), "storage type $7 is not valid");
    }

    @Test
    public void extendedFileBlocksOutsideTheVolume() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        ProdosFileEntry file = disk.createFile();
        file.setFilename("FORKED");
        file.setFiletype("BIN");
        file.setFileData(pattern(700, 6), pattern(100, 7));
        int extendedKeyBlock = file.getKeyPointer();

        // Resource fork (a seedling) points outside the volume.
        byte[] key = disk.readBlock(extendedKeyBlock);
        AppleUtil.setWordValue(key, ProdosFormatDisk.RESOURCE_FORK_ENTRY + 1, OUTSIDE);
        disk.writeBlock(extendedKeyBlock, key);
        ProdosFileEntry entry = listed(disk, "FORKED");
        assertDamaged(entry, "resource fork key block 4660");
        assertThrows(InvalidFormatException.class, entry::getResourceForkData);

        // Extended key block itself outside the volume; listing still gives a size.
        file.setKeyPointer(OUTSIDE);
        entry = listed(disk, "FORKED");
        assertEquals(DiskConstants.BLOCK_SIZE, entry.getSize());
        assertDamaged(entry, "extended key block 4660");
    }

    @Test
    public void soundFilesAreNotDamaged() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_800KB_DISK);
        byte[] seedling = pattern(100, 8);
        byte[] sapling = pattern(2000, 9);
        byte[] tree = pattern(140_000, 10);
        addFile(disk, "SEEDLING", seedling);
        addFile(disk, "SAPLING", sapling);
        addFile(disk, "TREE", tree);
        ProdosFileEntry forked = disk.createFile();
        forked.setFilename("FORKED");
        forked.setFiletype("BIN");
        forked.setFileData(pattern(700, 11), pattern(100, 12));

        for (FileEntry entry : disk.getFiles()) {
            assertEquals(Optional.empty(), entry.getDamage(), entry.getFilename());
        }
        assertArrayEquals(seedling, listed(disk, "SEEDLING").getFileData());
        assertArrayEquals(sapling, listed(disk, "SAPLING").getFileData());
        assertArrayEquals(tree, listed(disk, "TREE").getFileData());
        assertArrayEquals(pattern(700, 11), listed(disk, "FORKED").getFileData());
    }

    @Test
    public void deletingDamagedFilesFinishes() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        int freeBefore = disk.getFreeBlocks();
        addFile(disk, "KEYOUT", pattern(100, 13)).setKeyPointer(OUTSIDE);
        ProdosFileEntry sapling = addFile(disk, "DATAOUT", pattern(2000, 14));
        pointIndexEntry(disk, sapling.getKeyPointer(), 1, OUTSIDE);
        // KEYOUT keeps its original block allocated (now unreachable); DATAOUT loses one data block.
        int expectedFree = freeBefore - 1 - 1;

        assertTimeoutPreemptively(LIMIT, () -> {
            listed(disk, "KEYOUT").delete();
            listed(disk, "DATAOUT").delete();
        });
        assertEquals(expectedFree, disk.getFreeBlocks());
        assertTrue(disk.getFiles().stream().allMatch(FileEntry::isDeleted));
    }

    @Test
    public void diskCheckReportsDamagedFiles() throws Exception {
        ProdosFormatDisk disk = newDisk(DiskConstants.APPLE_140KB_DISK);
        addFile(disk, "GOOD", pattern(100, 15));
        addFile(disk, "KEYOUT", pattern(2000, 16)).setKeyPointer(OUTSIDE);
        addFile(disk, "ODDTYPE", pattern(100, 17)).setStorageType(0x09);

        List<DiskCheck.Finding> findings = new ProdosDiskCheck(disk, device).scan();

        List<String> damage = findings.stream()
                .filter(f -> ProdosDiskCheck.FILE.equals(f.classification()))
                .map(DiskCheck.Finding::description)
                .toList();
        assertEquals(2, damage.size(), findings.toString());
        assertTrue(damage.get(0).contains("File KEYOUT in /DAMAGED/ is damaged: key block 4660"), damage.get(0));
        assertTrue(damage.get(1).contains("File ODDTYPE in /DAMAGED/ is damaged: storage type $9"), damage.get(1));
    }
}
