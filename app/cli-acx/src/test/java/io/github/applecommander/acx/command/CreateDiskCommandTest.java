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
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import io.github.applecommander.acx.Main;
import org.applecommander.image.UniversalDiskImage;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** {@code acx create} writes a 2IMG image, header included, when the name ends in .2mg or .2img. */
public class CreateDiskCommandTest {
    @TempDir
    Path work;

    @Test
    public void createsProdos800kUniversalDiskImage() throws IOException, DiskException {
        Path image = work.resolve("new.2mg");

        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "800K", "-n", "TEST"));

        byte[] bytes = Files.readAllBytes(image);
        assertEquals(DiskConstants.APPLE_800KB_2IMG_DISK, bytes.length);
        assertHeader(bytes, DiskConstants.APPLE_800KB_DISK);
        FormattedDisk disk = open(image);
        assertInstanceOf(ProdosFormatDisk.class, disk);
        assertEquals("TEST", disk.getDiskName().replace("/", ""));
        ProdosFormatDisk prodos = (ProdosFormatDisk) disk;
        assertEquals(1600, prodos.getFreeBlocks() + prodos.getUsedBlocks());
    }

    @Test
    public void importIntoCreatedImageKeepsHeader() throws IOException, DiskException {
        Path image = work.resolve("new.2img");
        Path text = work.resolve("hello.txt");
        Files.writeString(text, "HELLO, WORLD\n", StandardCharsets.US_ASCII);
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-n", "TEST"));

        assertEquals(0, run("import", "-d", image.toString(), "--text", "--name", "HELLO", text.toString()));

        byte[] bytes = Files.readAllBytes(image);
        assertEquals(UniversalDiskImage.HEADER_SIZE + DiskConstants.APPLE_140KB_DISK, bytes.length);
        assertHeader(bytes, DiskConstants.APPLE_140KB_DISK);
        assertNotNull(open(image).getFile("HELLO"));
    }

    @Test
    public void createsDosUniversalDiskImageInProdosOrder() throws IOException {
        Path image = work.resolve("dos.2mg");

        assertEquals(0, run("create", "-d", image.toString(), "--dos"));

        byte[] bytes = Files.readAllBytes(image);
        assertHeader(bytes, DiskConstants.APPLE_140KB_DISK);
        assertInstanceOf(DosFormatDisk.class, open(image));
    }

    @Test
    public void rawImageNamesAreUnchanged() throws IOException {
        Path image = work.resolve("new.po");

        assertEquals(0, run("create", "-d", image.toString(), "--prodos"));

        assertEquals(DiskConstants.APPLE_140KB_DISK, Files.size(image));
    }

    @Test
    public void recognizesUniversalDiskImageNames() {
        assertTrue(CreateDiskCommand.isUniversalDiskImageName("A.2MG"));
        assertTrue(CreateDiskCommand.isUniversalDiskImageName("a.2img"));
        assertTrue(CreateDiskCommand.isUniversalDiskImageName("a.2mg.gz"));
        assertFalse(CreateDiskCommand.isUniversalDiskImageName("a.po"));
        assertFalse(CreateDiskCommand.isUniversalDiskImageName("a2mg"));
    }

    /** The 2IMG header: magic, ProDOS order, block count, data offset and data length. */
    private static void assertHeader(byte[] bytes, int dataLength) {
        ByteBuffer header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals("2IMG", new String(bytes, 0, 4, StandardCharsets.US_ASCII));
        assertEquals(UniversalDiskImage.HEADER_SIZE, header.getShort(0x08));
        assertEquals(1, header.getInt(0x0c), "ProDOS order");
        assertEquals(dataLength / 512, header.getInt(0x14), "blocks");
        assertEquals(UniversalDiskImage.HEADER_SIZE, header.getInt(0x18), "data offset");
        assertEquals(dataLength, header.getInt(0x1c), "data length");
    }

    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }

    private static FormattedDisk open(Path path) {
        Source source = Sources.create(path.toFile()).orElseThrow();
        return Disks.inspect(source).disks.getFirst();
    }
}
