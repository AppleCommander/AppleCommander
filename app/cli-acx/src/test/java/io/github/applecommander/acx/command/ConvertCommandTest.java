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
package io.github.applecommander.acx.command;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskException;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import io.github.applecommander.acx.Main;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code acx convert ARCHIVE -d DISK} must read ARCHIVE and write the disk it holds to DISK.
 */
public class ConvertCommandTest {
    /** A ShrinkIt disk archive that is one of the library's own test resources. */
    private static final Path SHRINKIT_DISK = Path.of("../../lib/ac-api/src/test/resources/disks/tipdisk1.sdk");

    @TempDir
    Path work;

    @Test
    public void convertsDiskCopyImageToProdosOrder() throws IOException, DiskException {
        FormattedDisk original = newProdosDisk(DiskConstants.APPLE_800KB_DISK);
        FileEntry hello = original.createFile();
        hello.setFilename("HELLO");
        hello.setFiletype("TXT");
        hello.setFileData("HELLO, WORLD\r".getBytes(StandardCharsets.US_ASCII));
        byte[] blocks = original.getSource().readAllBytes().asBytes();

        Path archive = work.resolve("hello.dc");
        Files.write(archive, diskCopy42("HELLO", blocks));
        Path disk = work.resolve("hello.po");

        assertEquals(0, run("convert", "-d", disk.toString(), archive.toString()));

        assertArrayEquals(blocks, Files.readAllBytes(disk), "the new image is the disk data without the DiskCopy header");
        FormattedDisk converted = inspect(disk);
        assertEquals(List.of("HELLO"), names(converted));
    }

    @Test
    public void convertsShrinkItDiskArchive() throws IOException {
        assertTrue(Files.isRegularFile(SHRINKIT_DISK), "test resource " + SHRINKIT_DISK);
        FormattedDisk inArchive = inspect(SHRINKIT_DISK);
        Path disk = work.resolve("tipdisk1.po");

        assertEquals(0, run("convert", "-d", disk.toString(), SHRINKIT_DISK.toString()));

        assertArrayEquals(inArchive.getSource().readAllBytes().asBytes(), Files.readAllBytes(disk));
        assertEquals(names(inArchive), names(inspect(disk)));
    }

    @Test
    public void missingArchiveWritesNothing() {
        Path disk = work.resolve("new.po");

        assertNotEquals(0, run("convert", "-d", disk.toString(), work.resolve("missing.sdk").toString()));

        assertFalse(Files.exists(disk));
    }

    @Test
    public void existingTargetNeedsForce() throws IOException {
        Path disk = work.resolve("existing.po");
        Files.write(disk, new byte[] { 1, 2, 3 });

        assertNotEquals(0, run("convert", "-d", disk.toString(), SHRINKIT_DISK.toString()));

        assertArrayEquals(new byte[] { 1, 2, 3 }, Files.readAllBytes(disk));
    }

    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }

    private static FormattedDisk inspect(Path path) {
        Source source = Sources.create(path.toFile()).orElseThrow();
        return Disks.inspect(source).disks.getFirst();
    }

    private static List<String> names(FormattedDisk disk) {
        try {
            return disk.getFiles().stream().map(FileEntry::getFilename).toList();
        } catch (DiskException e) {
            throw new RuntimeException(e);
        }
    }

    private static FormattedDisk newProdosDisk(int size) {
        Source source = DataBufferSource.create(size, "new.po").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        return ProdosFormatDisk.create("new.po", "CONVERT", device)[0];
    }

    /** A DiskCopy 4.2 image (84-byte header, no tags) holding an 800K disk. */
    private static byte[] diskCopy42(String name, byte[] data) {
        ByteBuffer image = ByteBuffer.allocate(84 + data.length);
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

    private static int checksum(byte[] data) {
        int checksum = 0;
        for (int i = 0; i < data.length; i += 2) {
            checksum += ((data[i] & 0xff) << 8) | (data[i + 1] & 0xff);
            checksum = Integer.rotateRight(checksum, 1);
        }
        return checksum;
    }
}
