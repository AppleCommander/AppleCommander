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
package org.applecommander.os.pascal;

import org.applecommander.device.BlockDevice;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.os.DiskOptimizer;

import java.util.Comparator;
import java.util.List;

/// "Krunch" a Pascal disk: move the files down so they follow the directory and
/// each other with no gaps, as the Pascal Filer's K command does. The older
/// `PascalFormatDisk` has its own optimizer; this one works on a `PascalFileStore`.
public class PascalFileStoreOptimizer implements DiskOptimizer, PascalConstants {
    private final PascalFileStore fileStore;
    private final BlockDevice device;

    public PascalFileStoreOptimizer(PascalFileStore fileStore, BlockDevice device) {
        this.fileStore = fileStore;
        this.device = device;
    }

    /// True when some file does not start right after the one before it (or the directory).
    @Override
    public boolean canOptimizeDisk() {
        int nextBlock = DIRECTORY_FIRST_BLOCK + DIRECTORY_BLOCKS;
        for (PascalFileEntry file : sortedFiles()) {
            if (file.getFirstBlock() != nextBlock) {
                return true;
            }
            nextBlock = file.getLastBlock();
        }
        return false;
    }

    /// Move each file down to the first free block after the one before it, in disk
    /// order. A file only ever moves to lower blocks, so copying its blocks in
    /// ascending order never overwrites a block not yet copied.
    @Override
    public void optimizeDisk() {
        int nextBlock = DIRECTORY_FIRST_BLOCK + DIRECTORY_BLOCKS;
        for (PascalFileEntry file : sortedFiles()) {
            int first = file.getFirstBlock();
            int blocks = file.getLastBlock() - first;
            if (first != nextBlock) {
                for (int i = 0; i < blocks; i++) {
                    device.writeBlock(nextBlock + i, device.readBlock(first + i));
                }
                file.setFirstBlock(nextBlock);
                file.setLastBlock(nextBlock + blocks);
            }
            nextBlock += blocks;
        }
        fileStore.notifyChangeListeners(FileStore.ChangeType.DATA_UPDATED);
    }

    private List<PascalFileEntry> sortedFiles() {
        return fileStore.getRootDirectory().getFiles().stream()
                .filter(entry -> !entry.isDeleted())
                .map(PascalFileEntry.class::cast)
                .sorted(Comparator.comparingInt(PascalFileEntry::getFirstBlock))
                .toList();
    }
}
