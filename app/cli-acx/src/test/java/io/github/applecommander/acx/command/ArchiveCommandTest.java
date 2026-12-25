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
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.ShrinkitSourceFactory;
import com.webcodepro.applecommander.storage.os.dos33.DosFileEntry;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import com.webcodepro.applecommander.util.Name;
import io.github.applecommander.acx.Main;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.OrderedTrackSectorDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.device.SectorOrder;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.shrinkit.HeaderBlock;
import org.applecommander.shrinkit.NuFileArchive;
import org.applecommander.shrinkit.ThreadKind;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ArchiveCommandTest {
    @TempDir
    Path temp;

    private static int acx(String... args) {
        return new CommandLine(new Main()).execute(args);
    }

    private static byte[] pattern(int length, int seed) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) {
            data[i] = (byte) (i * 7 + seed + (i >> 9));
        }
        return data;
    }

    private static List<HeaderBlock> read(Path archive) throws IOException {
        return new NuFileArchive(new ByteArrayInputStream(Files.readAllBytes(archive))).getHeaderBlocks();
    }

    private Path prodosDisk(String fileName, int size) throws Exception {
        Source source = DataBufferSource.create(size, fileName).get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create(fileName, "WORK", device)[0];
        add(disk, "README", "TXT", "HELLO\r".repeat(200).getBytes(StandardCharsets.US_ASCII), null);
        add(disk, "GAME/PLAY", "BIN", pattern(9000, 1), null);
        add(disk, "GAME/DATA/LEVEL1", "BIN", pattern(100, 2), null);
        add(disk, "TOOL", "S16", pattern(2000, 3), pattern(500, 4));
        Path path = temp.resolve(fileName);
        Files.write(path, source.readAllBytes().asBytes());
        return path;
    }

    private static void add(ProdosFormatDisk disk, String path, String type, byte[] data, byte[] resource)
            throws Exception {
        ProdosFileEntry file = (ProdosFileEntry) new Name(path).createEntry(disk);
        file.setFilename(path.substring(path.lastIndexOf('/') + 1));
        file.setFiletype(type);
        if (resource != null) {
            file.setFileData(data, resource);
        } else {
            file.setFileData(data);
        }
    }

    @Test
    public void archivesAllFilesWithFolders() throws Exception {
        Path disk = prodosDisk("work.po", DiskConstants.APPLE_140KB_DISK);
        Path shk = temp.resolve("work.shk");
        assertEquals(0, acx("archive", "-d", disk.toString(), "-o", shk.toString()));
        List<HeaderBlock> headers = read(shk);
        assertEquals(List.of("README", "GAME/PLAY", "GAME/DATA/LEVEL1", "TOOL"),
                headers.stream().map(HeaderBlock::getFilename).toList());
        assertArrayEquals(pattern(9000, 1), headers.get(1).getDataForkThreadRecord().orElseThrow().readThreadData());
        assertEquals(0x06, headers.get(1).getFileType());
        assertEquals(0xb3, headers.get(3).getFileType());
        assertEquals(5, headers.get(3).getStorageType());
        assertArrayEquals(pattern(500, 4), headers.get(3).getResourceForkThreadRecord().orElseThrow().readThreadData());
    }

    @Test
    public void archivesOneFolder() throws Exception {
        Path disk = prodosDisk("work.po", DiskConstants.APPLE_140KB_DISK);
        Path shk = temp.resolve("game.shk");
        assertEquals(0, acx("archive", "-d", disk.toString(), "-o", shk.toString(), "GAME/**"));
        assertEquals(List.of("GAME/PLAY", "GAME/DATA/LEVEL1"),
                read(shk).stream().map(HeaderBlock::getFilename).toList());
        Path top = temp.resolve("top.shk");
        assertEquals(0, acx("archive", "-d", disk.toString(), "-o", top.toString(), "GAME/*"));
        assertEquals(List.of("GAME/PLAY"), read(top).stream().map(HeaderBlock::getFilename).toList());
    }

    /// A plain Binary II file: folders first, then files; the extended file is skipped (exit 1).
    @Test
    public void bnyWritesPlainBinaryII() throws Exception {
        Path disk = prodosDisk("work.po", DiskConstants.APPLE_140KB_DISK);
        Path bny = temp.resolve("work.bny");
        assertEquals(1, acx("archive", "-d", disk.toString(), "-o", bny.toString()));
        byte[] b2 = Files.readAllBytes(bny);
        List<String> names = new java.util.ArrayList<>();
        int offset = 0;
        while (offset < b2.length) {
            names.add(new String(b2, offset + 24, b2[offset + 23], StandardCharsets.US_ASCII));
            int eof = (b2[offset + 20] & 0xff) | (b2[offset + 21] & 0xff) << 8 | (b2[offset + 22] & 0xff) << 16;
            if (names.size() == 3) {
                assertArrayEquals(pattern(9000, 1), java.util.Arrays.copyOfRange(b2, offset + 128, offset + 128 + eof));
            }
            if (b2[offset + 127] == 0) break;
            offset += 128 + (eof + 127) / 128 * 128;
        }
        assertEquals(List.of("README", "GAME", "GAME/PLAY", "GAME/DATA", "GAME/DATA/LEVEL1"), names);

        Path only = temp.resolve("game.bin");
        assertEquals(0, acx("archive", "--bny", "-d", disk.toString(), "-o", only.toString(), "GAME/*"));
        assertEquals(128 + 128 + 9088, Files.size(only));     // GAME, then GAME/PLAY
    }

    @Test
    public void bxyNameWrapsInBinaryII() throws Exception {
        Path disk = prodosDisk("work.po", DiskConstants.APPLE_140KB_DISK);
        Path bxy = temp.resolve("work.bxy");
        assertEquals(0, acx("archive", "-d", disk.toString(), "-o", bxy.toString(), "--uncompressed"));
        byte[] bytes = Files.readAllBytes(bxy);
        assertEquals(0x0a, bytes[0]);
        assertEquals("WORK.BXY", new String(bytes, 24, bytes[23], StandardCharsets.US_ASCII));
        assertEquals(4, read(bxy).size());
    }

    @Test
    public void existingArchiveNeedsForce() throws Exception {
        Path disk = prodosDisk("work.po", DiskConstants.APPLE_140KB_DISK);
        Path shk = temp.resolve("work.shk");
        Files.write(shk, new byte[] { 1, 2, 3 });
        assertNotEquals(0, acx("archive", "-d", disk.toString(), "-o", shk.toString()));
        assertArrayEquals(new byte[] { 1, 2, 3 }, Files.readAllBytes(shk));
        assertEquals(0, acx("archive", "-d", disk.toString(), "-o", shk.toString(), "-f"));
        assertEquals(4, read(shk).size());
    }

    /// A DOS 3.3 disk in DOS sector order with binary, Applesoft and text files.
    private Path dosDisk() throws Exception {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "dos.do").get();
        TrackSectorDevice device = new OrderedTrackSectorDevice(source, SectorOrder.DOS);
        DosFormatDisk disk = DosFormatDisk.create("dos.do", device)[0];
        DosFileEntry bin = disk.createFile();
        bin.setFilename("PROGRAM");
        bin.setFiletype("B");
        bin.setAddress(0x6000);
        bin.setFileData(pattern(1234, 5));
        DosFileEntry bas = disk.createFile();
        bas.setFilename("HELLO");
        bas.setFiletype("A");
        bas.setFileData(new byte[] { 0x07, 0x08, 0x0a, 0x00, (byte) 0xba, 0x22, 0x48, 0x49, 0x00, 0x00, 0x00 });
        DosFileEntry txt = disk.createFile();
        txt.setFilename("NOTES");
        txt.setFiletype("T");
        txt.setFileData("NOTE\r".getBytes(StandardCharsets.US_ASCII));
        Path path = temp.resolve("dos.do");
        Files.write(path, source.readAllBytes().asBytes());
        return path;
    }

    @Test
    public void dosFileTypesBecomeProdosTypes() throws Exception {
        Path shk = temp.resolve("dos.shk");
        assertEquals(0, acx("archive", "-d", dosDisk().toString(), "-o", shk.toString()));
        List<HeaderBlock> headers = read(shk);
        assertEquals(List.of("PROGRAM", "HELLO", "NOTES"), headers.stream().map(HeaderBlock::getFilename).toList());
        assertEquals(0x06, headers.get(0).getFileType());
        assertEquals(0x6000, headers.get(0).getExtraType());
        assertArrayEquals(pattern(1234, 5), headers.get(0).getDataForkThreadRecord().orElseThrow().readThreadData());
        assertEquals(0xfc, headers.get(1).getFileType());
        assertEquals(0x0801, headers.get(1).getExtraType());
        assertEquals(11, headers.get(1).getDataForkThreadRecord().orElseThrow().readThreadData().length);
        assertEquals(0x04, headers.get(2).getFileType());
        assertEquals(1, headers.get(0).getFileSysId());
        assertNull(headers.get(0).getCreateWhen());
    }

    /// Independent DOS-order to ProDOS-block-order conversion: block k of a track holds DOS
    /// logical sectors {0,14}, {13,12}, {11,10}, {9,8}, {7,6}, {5,4}, {3,2}, {1,15}.
    private static byte[] dosOrderToBlocks(byte[] dos) {
        int[][] map = { {0, 14}, {13, 12}, {11, 10}, {9, 8}, {7, 6}, {5, 4}, {3, 2}, {1, 15} };
        byte[] blocks = new byte[dos.length];
        for (int block = 0; block < 280; block++) {
            int track = block / 8;
            for (int half = 0; half < 2; half++) {
                int sector = map[block % 8][half];
                System.arraycopy(dos, (track * 16 + sector) * 256, blocks, block * 512 + half * 256, 256);
            }
        }
        return blocks;
    }

    @Test
    public void sdkFromDosOrderDisk() throws Exception {
        Path dos = dosDisk();
        Path sdk = temp.resolve("dos.sdk");
        assertEquals(0, acx("archive", "-d", dos.toString(), "-o", sdk.toString()));
        HeaderBlock header = read(sdk).getFirst();
        assertEquals(2, header.getFileSysId());
        assertEquals(280, header.getExtraType());
        assertEquals("DOS", header.getFilename());
        byte[] expected = dosOrderToBlocks(Files.readAllBytes(dos));
        assertArrayEquals(expected, header.findThreadRecord(ThreadKind.DISK_IMAGE).orElseThrow().readThreadData());

        Source source = DataBufferSource.create(Files.readAllBytes(sdk), "dos.sdk").get();
        Source unpacked = new ShrinkitSourceFactory().fromSource(source).orElseThrow();
        FormattedDisk disk = Disks.inspect(unpacked).disks.getFirst();
        assertInstanceOf(DosFormatDisk.class, disk);
        assertEquals(3, disk.getFiles().size());
    }

    @Test
    public void sdkFromProdosDisks() throws Exception {
        for (int size : new int[] { DiskConstants.APPLE_140KB_DISK, DiskConstants.APPLE_800KB_DISK }) {
            Path disk = prodosDisk("work" + size + ".po", size);
            Path sdk = temp.resolve("work" + size + ".out");
            assertEquals(0, acx("archive", "--sdk", "-d", disk.toString(), "-o", sdk.toString()));
            HeaderBlock header = read(sdk).getFirst();
            assertEquals("WORK", header.getFilename());
            assertEquals(1, header.getFileSysId());
            assertEquals(512, header.getStorageType());
            assertEquals(size / 512, header.getExtraType());
            assertArrayEquals(Files.readAllBytes(disk),
                    header.findThreadRecord(ThreadKind.DISK_IMAGE).orElseThrow().readThreadData());
        }
    }

    @Test
    public void prodosNames() {
        assertEquals("WORK.BXY", ArchiveCommand.prodosName("work.bxy"));
        assertEquals("A1.DISK.ARCHIVE", ArchiveCommand.prodosName("1 disk archive.bxy"));
    }
}
