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
package org.applecommander.image;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskException;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Changing a disk inside an image container and saving it must keep the container:
 * its header, and for DiskCopy 4.2 a data checksum that matches the new data.
 */
public class SaveImageContainerTest {
    @TempDir
    Path work;

    @Test
    public void savingDiskCopyImageKeepsHeaderAndUpdatesChecksum() throws IOException, DiskException {
        byte[] blocks = blankProdos(DiskConstants.APPLE_800KB_DISK);
        Path image = work.resolve("test.dc");
        Files.write(image, diskCopy42("TEST", blocks));

        FormattedDisk disk = open(image);
        addFile(disk, "HELLO", "HELLO, WORLD\r");
        disk.save();

        byte[] saved = Files.readAllBytes(image);
        assertEquals(DiskCopyImage.HEADER_SIZE + blocks.length, saved.length, "DiskCopy header kept");
        assertArrayEquals(Arrays.copyOf(diskCopy42("TEST", blocks), 64), Arrays.copyOf(saved, 64), "disk name kept");
        byte[] data = Arrays.copyOfRange(saved, DiskCopyImage.HEADER_SIZE, saved.length);
        assertFalse(Arrays.equals(blocks, data), "the new file is in the saved data");
        assertEquals(checksum(data), ByteBuffer.wrap(saved).getInt(0x48), "data checksum matches the saved data");

        DiskCopyImage.Info info = new DiskCopyImage(DataBufferSource.create(saved, "saved.dc").get()).getInfo();
        assertEquals(info.calculatedDataChecksum(), info.dataChecksum());
        assertNotNull(open(image).getFile("HELLO"));
    }

    @Test
    public void savingUniversalDiskImageKeepsHeader() throws IOException, DiskException {
        Path image = work.resolve("test.2mg");
        Files.write(image, universalDiskImage(DiskConstants.APPLE_140KB_DISK));
        byte[] before = Files.readAllBytes(image);
        assertEquals(UniversalDiskImage.HEADER_SIZE + DiskConstants.APPLE_140KB_DISK, before.length);

        FormattedDisk disk = open(image);
        addFile(disk, "HELLO", "HELLO, WORLD\r");
        disk.save();

        byte[] saved = Files.readAllBytes(image);
        assertEquals(before.length, saved.length, "2IMG header kept");
        assertArrayEquals(Arrays.copyOf(before, UniversalDiskImage.HEADER_SIZE),
                Arrays.copyOf(saved, UniversalDiskImage.HEADER_SIZE), "2IMG header unchanged");
        assertNotNull(open(image).getFile("HELLO"));
    }

    /** A 2IMG image of a blank ProDOS disk, as UniversalDiskImage.create() makes it. */
    private static byte[] universalDiskImage(int size) {
        Source raw = DataBufferSource.create(UniversalDiskImage.HEADER_SIZE + size, "test.2mg").get();
        DataBuffer header = raw.readBytes(0, UniversalDiskImage.HEADER_SIZE);
        header.writeIntBE(UniversalDiskImage.MAGIC);
        header.writeFixedLengthString(UniversalDiskImage.AC_CREATOR, 4);
        header.writeShort(UniversalDiskImage.HEADER_SIZE);
        header.writeShort(1);                               // version
        header.writeInt(1);                                 // ProDOS order
        header.writeInt(0);                                 // flags
        header.writeInt(size / DiskConstants.BLOCK_SIZE);   // ProDOS blocks
        header.writeInt(UniversalDiskImage.HEADER_SIZE);    // offset to the disk data
        header.writeInt(size);                              // bytes of disk data
        UniversalDiskImage image = new UniversalDiskImage(raw);
        BlockDevice device = new ProdosOrderedBlockDevice(image, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk.create("test.2mg", "TEST", device);
        return raw.readAllBytes().asBytes();
    }

    private static FormattedDisk open(Path image) {
        Source source = Sources.create(image.toFile()).orElseThrow();
        return Disks.inspect(source).disks.getFirst();
    }

    private static void addFile(FormattedDisk disk, String name, String text) throws DiskException {
        FileEntry file = disk.createFile();
        file.setFilename(name);
        file.setFiletype("TXT");
        file.setFileData(text.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] blankProdos(int size) {
        Source source = DataBufferSource.create(size, "blank.po").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk.create("blank.po", "TEST", device);
        return source.readAllBytes().asBytes();
    }

    /** A DiskCopy 4.2 image (84-byte header, no tags) of an 800K disk. */
    static byte[] diskCopy42(String name, byte[] data) {
        ByteBuffer image = ByteBuffer.allocate(DiskCopyImage.HEADER_SIZE + data.length);
        image.put((byte) name.length());
        image.put(name.getBytes(StandardCharsets.US_ASCII));
        image.position(64);
        image.putInt(data.length);      // data size
        image.putInt(0);                // tag size
        image.putInt(checksum(data));   // data checksum
        image.putInt(0);                // tag checksum
        image.put((byte) 1);            // 800K
        image.put((byte) 0x24);         // Apple II 800K format byte
        image.putShort((short) 0x0100); // "private" word, always $0100
        image.put(data);
        return image.array();
    }

    static int checksum(byte[] data) {
        int checksum = 0;
        for (int i = 0; i < data.length; i += 2) {
            checksum += ((data[i] & 0xff) << 8) | (data[i + 1] & 0xff);
            checksum = Integer.rotateRight(checksum, 1);
        }
        return checksum;
    }
}
