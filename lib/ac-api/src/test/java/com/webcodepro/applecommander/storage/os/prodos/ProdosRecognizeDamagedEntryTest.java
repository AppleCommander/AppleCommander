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
import com.webcodepro.applecommander.storage.DiskFactory;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A ProDOS disk whose volume directory holds a file entry pointing outside the volume used to
 * be refused whole ("not recognized"), so the damaged file could not even be listed. A clear
 * file entry (ProDOS name, known storage type) on a volume with a ProDOS name is now kept and
 * listed as damaged; entries that do not look like ProDOS at all still rule the format out.
 */
public class ProdosRecognizeDamagedEntryTest {
    /** Well past the end of a 140K (280 block) volume. */
    private static final int OUTSIDE = 0x1234;
    /** The volume directory's first block. */
    private static final int VOLUME_DIRECTORY = 2;

    private Source source;
    private ProdosFormatDisk disk;

    /** SOUND1, BROKEN (key block outside the volume) and SOUND2 in the volume directory. */
    private void makeDisk() throws Exception {
        source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "damaged.po").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        disk = ProdosFormatDisk.create("damaged.po", "SOUNDS", device)[0];
        addFile("SOUND1", 300);
        addFile("BROKEN", 100).setKeyPointer(OUTSIDE);
        addFile("SOUND2", 700);
    }

    private ProdosFileEntry addFile(String name, int length) throws Exception {
        ProdosFileEntry file = disk.createFile();
        file.setFilename(name);
        file.setFiletype("BIN");
        file.setFileData(new byte[length]);
        return file;
    }

    /** Offset of the directory entry named {@code name} in the volume directory's first block. */
    private int entryOffset(byte[] block, String name) {
        for (int i = 0x2b; i + 0x27 <= block.length; i += 0x27) {
            int length = block[i] & 0x0f;
            if (length == name.length() && new String(block, i + 1, length).equals(name)) {
                return i;
            }
        }
        throw new AssertionError(name + " has no entry");
    }

    private void changeVolumeDirectory(java.util.function.Consumer<byte[]> change) {
        byte[] block = disk.readBlock(VOLUME_DIRECTORY);
        change.accept(block);
        disk.writeBlock(VOLUME_DIRECTORY, block);
    }

    private Optional<FormattedDisk> recognized() {
        DiskFactory.Context ctx = Disks.inspect(source);
        return ctx.disks.stream().filter(d -> d instanceof ProdosFormatDisk).findFirst();
    }

    @Test
    public void diskWithADamagedEntryIsRecognizedAndTheEntryListedAsDamaged() throws Exception {
        makeDisk();
        FormattedDisk found = recognized().orElseThrow(() -> new AssertionError("disk not recognized"));
        List<FileEntry> files = found.getFiles();
        assertEquals(List.of("SOUND1", "BROKEN", "SOUND2"), files.stream().map(FileEntry::getFilename).toList());
        ProdosFileEntry broken = (ProdosFileEntry) files.get(1);
        assertEquals(Optional.of("key block 4660 is outside the volume (280 blocks)"), broken.getDamage());
        assertTrue(((ProdosFileEntry) files.get(0)).getDamage().isEmpty());
        assertEquals(700, files.get(2).getFileData().length);
    }

    @Test
    public void entryWithoutAProdosNameStillRulesProdosOut() throws Exception {
        makeDisk();
        changeVolumeDirectory(block -> {
            int at = entryOffset(block, "BROKEN");
            block[at + 1] = (byte) 0xff;
        });
        assertTrue(recognized().isEmpty());
    }

    @Test
    public void entryWithAnUnknownStorageTypeStillRulesProdosOut() throws Exception {
        makeDisk();
        changeVolumeDirectory(block -> {
            int at = entryOffset(block, "BROKEN");
            block[at] = (byte) (0x60 | (block[at] & 0x0f));
        });
        assertTrue(recognized().isEmpty());
    }

    @Test
    public void volumeWithoutAProdosNameStillRulesProdosOut() throws Exception {
        makeDisk();
        changeVolumeDirectory(block -> block[0x05] = '1');
        assertTrue(recognized().isEmpty());
    }

    @Test
    public void soundDiskWithAnOddVolumeNameIsStillRecognized() throws Exception {
        makeDisk();
        disk.getFiles().stream()
                .filter(f -> f.getFilename().equals("BROKEN"))
                .findFirst().orElseThrow().delete();
        changeVolumeDirectory(block -> block[0x05] = '1');
        assertTrue(recognized().isPresent(), "the name check applies only when an entry is damaged");
    }
}
