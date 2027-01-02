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

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.DiskException;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.Coordinate;
import org.applecommander.os.DiskCheck;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

public class ProdosDiskCheck implements DiskCheck {
    private static final Logger LOG = Logger.getLogger(ProdosDiskCheck.class.getName());

    // Classifications - maybe an enum?
    public static final String DIRECTORY = "directory";
    public static final String ALLOCATION = "allocation";
    public static final String FILE = "file";

    private final ProdosFormatDisk disk;
    private final BlockDevice device;

    private final List<Finding> findings = new ArrayList<>();
    private final BitSet usedBlocks = new BitSet();
    private boolean applePascalAreaFound = false;

    public ProdosDiskCheck(ProdosFormatDisk disk, BlockDevice device) {
        this.disk = disk;
        this.device = device;
    }

    @Override
    public List<Finding> scan() throws Exception {
        initVolumeBitmap();
        int fileCount = handleSubdirectory(disk, 2);
        checkDirectoryFileCount(disk.getVolumeHeader(), fileCount);
        checkDirectoryEntryConstants(disk.getVolumeHeader());
        checkVolumeBitmap();
        return findings;
    }

    private int handleSubdirectory(DirectoryEntry parentDirectory, int parentKeyPointer) throws DiskException {
        int fileCount = 0;
        for (var entry : parentDirectory.getFiles()) {
            switch (entry) {
                case ProdosDirectoryEntry subdirectory -> {
                    fileCount++;
                    markDirectoryBlocks(usedBlocks, subdirectory.getKeyPointer());
                    checkSubdirectoryHeaderPointer(subdirectory, parentKeyPointer, parentDirectory.getDirname());
                    int files = handleSubdirectory(subdirectory, subdirectory.getKeyPointer());
                    checkDirectoryFileCount(subdirectory.getSubdirectoryHeader(), files);
                    checkDirectoryEntryConstants(subdirectory.getSubdirectoryHeader());
                }
                case ProdosFileEntry file -> {
                    checkFileDamage(file, parentDirectory.getDirname());
                    switch (file.getStorageType()) {
                        case 0x00 -> { /* Deleted file - ignore */ }
                        case 0x01 -> markBlock(usedBlocks, file.getKeyPointer());
                        case 0x02 -> markIndexBlocks(usedBlocks, file.getKeyPointer(), false);
                        case 0x03 -> markIndexBlocks(usedBlocks, file.getKeyPointer(), true);
                        case 0x04 -> applePascalAreaFound = true;
                        case 0x05 -> markExtendedFile(usedBlocks, file.getKeyPointer());
                        case 0x0d -> { /* Subdirectory file, should never get here? */ }
                        case 0x0e -> { /* Subdirectory Header - ignore */ }
                        case 0x0f -> { /* Volume Directory Header - ignore */ }
                        default -> { /* Not a ProDOS storage type; reported by checkFileDamage. */ }
                    }
                    if (!file.isDeleted()) fileCount++;
                }
                default -> throw new RuntimeException("Unexpected file entry type: " + entry.getClass().getName());
            }
        }
        return fileCount;
    }

    private void checkFileDamage(ProdosFileEntry file, String directoryName) {
        disk.getDamage(file).ifPresent(damage -> {
            String description = String.format("File %s in %s is damaged: %s.",
                    file.getFilename(), directoryName, damage);
            findings.add(new Finding(description, Optional.empty(), FILE,
                    Coordinate.block(file.getFileEntryBlock())));
        });
    }
    private void checkSubdirectoryHeaderPointer(ProdosDirectoryEntry subdirectory, int parentHeaderPointer, String parentName) {
        final String pointingAtVolumeHeader = "Subdirectory %s is not pointing to the key block of disk %s.";
        final String pointingAtSubdirectoryHeader = "Subdirectory %s is not pointing to the key block of directory %s.";
        if (subdirectory.getHeaderPointer() != parentHeaderPointer) {
            String description = String.format(parentHeaderPointer == 2 ? pointingAtVolumeHeader : pointingAtSubdirectoryHeader,
                    subdirectory.getDirname(), parentName);
            Finding finding = new Finding(description,
                    Optional.of(() -> subdirectory.setHeaderPointer(parentHeaderPointer)),
                    DIRECTORY, Coordinate.block(subdirectory.getFileEntryBlock()));
            findings.add(finding);
        }
    }
    private void checkDirectoryFileCount(ProdosCommonDirectoryHeader commonDirectoryHeader, int fileCount) {
        if (commonDirectoryHeader.getFileCount() != fileCount) {
            final String description = String.format("File count for directory %s does not match. Counted %d but header has %d.",
                    commonDirectoryHeader.getName(), fileCount, commonDirectoryHeader.getFileCount());
            Finding finding = new Finding(description,
                    Optional.of(() -> commonDirectoryHeader.setFileCount(fileCount)),
                    DIRECTORY, Coordinate.block(commonDirectoryHeader.getFileEntryBlock()));
            findings.add(finding);
        }
    }
    private void checkDirectoryEntryConstants(ProdosCommonDirectoryHeader commonDirectoryHeader) {
        if (commonDirectoryHeader.getEntryLength() != 0x27) {
            final String description = String.format("Field 'entry_length' is usually $27. For directory %s it is $%02X.",
                    commonDirectoryHeader.getName(), commonDirectoryHeader.getEntryLength());
            Finding finding = new Finding(description,
                    Optional.of(commonDirectoryHeader::setEntryLength),
                    DIRECTORY, Coordinate.block(commonDirectoryHeader.getFileEntryBlock()));
            findings.add(finding);
        }
        if (commonDirectoryHeader.getEntriesPerBlock() != 0x0d) {
            final String description = String.format("Field 'entries_per_block' is usually $0D. For directory %s it is $%02X.",
                    commonDirectoryHeader.getName(), commonDirectoryHeader.getEntriesPerBlock());
            Finding finding = new Finding(description,
                    Optional.of(commonDirectoryHeader::setEntriesPerBlock),
                    DIRECTORY, Coordinate.block(commonDirectoryHeader.getFileEntryBlock()));
            findings.add(finding);
        }
    }

    private void initVolumeBitmap() {
        // Boot block(s)
        usedBlocks.set(0, 2);
        // Volume directory
        markDirectoryBlocks(usedBlocks, 2);
        // Volume bitmap
        int block = disk.getVolumeHeader().getBitMapPointer();
        usedBlocks.set(block, block + disk.getVolumeBitmapBlockCount());
    }
    private void checkVolumeBitmap() throws DiskException {
        // ProDOS only allows 65535 blocks
        if (Math.min(device.getGeometry().blocksOnDevice(),65535) != disk.getBitmapLength()) {
            String description = String.format("""
                        Blocks on device and ProDOS total blocks do not match (%d != %d). \
                        This could be due to sparse allocation of the image -or- a genuine mismatch. \
                        Skipping allocation scan.""",
                device.getGeometry().blocksOnDevice(), disk.getBitmapLength());
            Finding finding = new Finding(description,
                    Optional.empty(),
                    ALLOCATION, Coordinate.block(2));
            findings.add(finding);
            return;
        }

        // Identify known problem areas
        if (applePascalAreaFound) {
            Finding finding = new Finding("An Apple Pascal Area was found, making block allocation incomplete.",
                    Optional.empty(), ALLOCATION, Coordinate.block(2));
            findings.add(finding);
            return;
        }
        // Figure out allocation errors
        List<Integer> allocationErrors = new ArrayList<>();
        byte[] volumeBitMap = disk.readVolumeBitMap();
        for (int block = 0; block < device.getGeometry().blocksOnDevice(); block++) {
            if (disk.isBlockUsed(volumeBitMap, block) != usedBlocks.get(block)) {
                allocationErrors.add(block);
            }
        }
        if (!allocationErrors.isEmpty()) {
            String description = String.format("There are %d block allocation errors.", allocationErrors.size());
            Optional<Runnable> action = Optional.empty();
            if (allocationErrors.size() < 10) {
                description = String.format("There are block allocation errors for: %s.", allocationErrors);
                action = Optional.of(() -> {
                    // Note that we only offer to fix the allocations if the count is rather minimal.
                    for (int b = 0; b < device.getGeometry().blocksOnDevice(); b++) {
                        if (usedBlocks.get(b)) {
                            disk.setBlockUsed(volumeBitMap, b);
                        }
                        else {
                            disk.setBlockFree(volumeBitMap, b);
                        }
                        disk.writeVolumeBitMap(volumeBitMap);
                    }
                });
            }
            Finding finding = new Finding(description,
                    action, ALLOCATION, Coordinate.block(disk.getVolumeHeader().getBitMapPointer()));
            findings.add(finding);
        }
    }
    private void markDirectoryBlocks(BitSet usedBlocks, int block) {
        while (block != 0) {
            usedBlocks.set(block);
            DataBuffer data = device.readBlock(block);
            block = data.getUnsignedShort(2);
        }
    }
    /**
     * A GS/OS extended file (storage type $5): the extended key block holds a mini-entry for
     * the data fork at +$00 and the resource fork at +$100, each a storage type byte and a
     * key block, as ProDOS 8 Technical Note #25 describes. Mark the key block and both forks.
     */
    private void markExtendedFile(BitSet usedBlocks, int keyBlock) {
        if (!disk.isInVolume(keyBlock)) {
            return;
        }
        usedBlocks.set(keyBlock);
        DataBuffer extended = device.readBlock(keyBlock);
        for (int offset : new int[] { 0x000, 0x100 }) {
            int storageType = extended.getUnsignedByte(offset) & 0x0f;
            int forkKeyBlock = extended.getUnsignedShort(offset + 1);
            switch (storageType) {
                case 0x01 -> markBlock(usedBlocks, forkKeyBlock);
                case 0x02 -> markIndexBlocks(usedBlocks, forkKeyBlock, false);
                case 0x03 -> markIndexBlocks(usedBlocks, forkKeyBlock, true);
                default -> { /* Not a fork storage type; reported by checkFileDamage. */ }
            }
        }
    }
    /** Blocks outside the volume (in a damaged file) are reported as damage, not marked. */
    private void markBlock(BitSet usedBlocks, int block) {
        if (disk.isInVolume(block)) {
            usedBlocks.set(block);
        }
    }
    private void markIndexBlocks(BitSet usedBlocks, int block, boolean masterIndexBlock) {
        if (!disk.isInVolume(block)) {
            return;
        }
        usedBlocks.set(block);
        DataBuffer data = device.readBlock(block);
        for (int i=0; i<256; i++) {
            block = data.getUnsignedByte(i) + (data.getUnsignedByte(0x100+i)<<8);
            markBlock(usedBlocks, block);
            if (block > 0 && masterIndexBlock) {
                markIndexBlocks(usedBlocks, block, false);
            }
        }
    }
}
