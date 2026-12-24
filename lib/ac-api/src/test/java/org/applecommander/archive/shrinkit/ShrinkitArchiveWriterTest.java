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
package org.applecommander.archive.shrinkit;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskFileStoreAdapter;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.ShrinkitSourceFactory;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import com.webcodepro.applecommander.util.Name;
import com.webcodepro.applecommander.util.ShrinkItUtilities;
import org.applecommander.archive.shrinkit.ShrinkitArchiveWriter.Compression;
import org.applecommander.archive.shrinkit.ShrinkitArchiveWriter.FileRecord;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.FileStores;
import org.applecommander.shrinkit.HeaderBlock;
import org.applecommander.shrinkit.NuFileArchive;
import org.applecommander.shrinkit.ThreadFormat;
import org.applecommander.shrinkit.ThreadKind;
import org.applecommander.shrinkit.ThreadRecord;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.GregorianCalendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class ShrinkitArchiveWriterTest {
    private static final java.util.Date ARCHIVED = new GregorianCalendar(2026, 11, 24, 10, 30, 15).getTime();
    private static final java.util.Date CREATED = new GregorianCalendar(1993, 0, 1, 8, 5).getTime();
    private static final java.util.Date MODIFIED = new GregorianCalendar(2026, 11, 31, 23, 59).getTime();

    // ---- CRC ----

    @Test
    public void crcMatchesPublishedCheckValues() {
        byte[] check = "123456789".getBytes(StandardCharsets.US_ASCII);
        // CRC-16/XMODEM (seed 0) and CRC-16/CCITT-FALSE (seed $FFFF) check values
        assertEquals(0x31c3, NufxCrc16.compute(NufxCrc16.HEADER_SEED, check));
        assertEquals(0x29b1, NufxCrc16.compute(NufxCrc16.THREAD_SEED, check));
        assertEquals(0x0000, NufxCrc16.compute(0, new byte[0]));
    }

    @Test
    public void crcMatchesARealShrinkItArchive() throws IOException {
        // tipdisk1.sdk was written by ShrinkIt: master header CRC at +6 covers +8..+47, and the
        // record header CRC at +4 covers +6 through the end of its three thread headers.
        byte[] sdk = Files.readAllBytes(Path.of("src/test/resources/disks/tipdisk1.sdk"));
        assertEquals(word(sdk, 6), NufxCrc16.update(0, sdk, 8, 40));
        int record = 48;
        int threads = word(sdk, record + 10);
        // attribute count (60) ends with the filename length field (0 here)
        assertEquals(60, word(sdk, record + 6));
        assertEquals(0, word(sdk, record + 58));
        int headerLength = 60 + 16 * threads;
        assertEquals(word(sdk, record + 4), NufxCrc16.update(0, sdk, record + 6, headerLength - 6));
    }

    // ---- file archives ----

    private static byte[] pattern(int length, int seed) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) {
            data[i] = (byte) (i * 7 + seed + (i >> 9));
        }
        return data;
    }

    private static byte[] text(int length) {
        StringBuilder sb = new StringBuilder();
        int line = 0;
        while (sb.length() < length) {
            sb.append(String.format("%5d PRINT \"HELLO, WORLD\"; REM LINE %d\r", 10 * line, line));
            line++;
        }
        return sb.substring(0, length).getBytes(StandardCharsets.US_ASCII);
    }

    /// An 800K ProDOS disk with seedling, sapling, tree, empty and extended files, in folders.
    private static ProdosFormatDisk sampleDisk() throws Exception {
        Source source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "sample").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create("sample.po", "SAMPLE", device)[0];
        addFile(disk, "SEEDLING", "TXT", 0x0000, 0xe3, text(300), null);
        addFile(disk, "SAPLING", "BIN", 0x2000, 0x21, pattern(5000, 1), null);
        addFile(disk, "TREE", "BIN", 0x0800, 0xc3, text(140_000), null);
        addFile(disk, "EMPTY", "TXT", 0x0000, 0xe3, new byte[0], null);
        addFile(disk, "FORKED", "S16", 0x0100, 0xe3, pattern(700, 2), pattern(300, 3));
        addFile(disk, "SUB/INNER.TEXT", "TXT", 0x0000, 0xe3, text(1000), null);
        addFile(disk, "SUB/DEEPER/LAST", "BIN", 0x1234, 0xe3, pattern(64, 4), null);
        return disk;
    }

    private static void addFile(ProdosFormatDisk disk, String path, String type, int aux, int access,
                                byte[] data, byte[] resource) throws Exception {
        ProdosFileEntry file = (ProdosFileEntry) new Name(path).createEntry(disk);
        file.setFilename(path.substring(path.lastIndexOf('/') + 1));
        file.setFiletype(type);
        if (resource != null) {
            file.setFileData(data, resource);
        } else {
            file.setFileData(data);
        }
        file.setAuxiliaryType(aux);
        file.setLocked(access != 0xe3);
        file.setCreationDate(CREATED);
        file.setLastModificationDate(MODIFIED);
    }

    /// Collect the disk's files as the acx command does: full path with "/" and the adapter entry.
    private static Map<String, FileEntry> filesOf(FormattedDisk disk) {
        Map<String, FileEntry> files = new LinkedHashMap<>();
        com.webcodepro.applecommander.util.filestreamer.FileStreamer.forDisks(disk)
                .includeTypeOfFile(com.webcodepro.applecommander.util.filestreamer.TypeOfFile.FILE)
                .stream()
                .forEach(tuple -> files.put(tuple.fullPath(),
                        new DiskFileStoreAdapter.DiskFileEntryAdapter(null, null, tuple.fileEntry)));
        return files;
    }

    private static byte[] archive(Map<String, FileEntry> files, Compression compression) {
        ShrinkitArchiveWriter writer = new ShrinkitArchiveWriter().compression(compression).archiveWhen(ARCHIVED);
        files.forEach((path, entry) -> writer.addFile(ShrinkitArchiveWriter.fromFileEntry(entry, path)));
        return writer.toNuFX();
    }

    private static NuFileArchive read(byte[] archive) throws IOException {
        return new NuFileArchive(new ByteArrayInputStream(archive));
    }

    @ParameterizedTest
    @EnumSource(Compression.class)
    public void filesRoundTripThroughTheReader(Compression compression) throws Exception {
        Map<String, FileEntry> files = filesOf(sampleDisk());
        assertEquals(List.of("SEEDLING", "SAPLING", "TREE", "EMPTY", "FORKED", "SUB/INNER.TEXT", "SUB/DEEPER/LAST"),
                new ArrayList<>(files.keySet()));
        byte[] shk = archive(files, compression);

        NuFileArchive nufx = read(shk);
        assertTrue(nufx.getMasterHeaderBlock().isValidCrc());
        assertEquals(files.size(), nufx.getMasterHeaderBlock().getTotalRecords());
        assertEquals(shk.length, nufx.getMasterHeaderBlock().getMasterEof());
        assertEquals(2, nufx.getMasterHeaderBlock().getMasterVersion());
        List<HeaderBlock> headers = nufx.getHeaderBlocks();
        int i = 0;
        boolean anyCompressed = false;
        for (Map.Entry<String, FileEntry> e : files.entrySet()) {
            HeaderBlock header = headers.get(i++);
            var attributes = e.getValue().getProdosAttributes();
            byte[] data = e.getValue().getDataFork().asBytes();
            Optional<byte[]> resource = e.getValue().getResourceFork().map(b -> b.asBytes());

            assertEquals(e.getKey(), header.getFilename());
            assertEquals("/", header.getFileSystemSeparator());
            assertEquals(3, header.getVersionNumber());
            assertEquals(1, header.getFileSysId());
            assertEquals(attributes.fileType(), header.getFileType(), e.getKey());
            assertEquals(attributes.auxType(), header.getExtraType(), e.getKey());
            assertEquals(attributes.access(), header.getAccess(), e.getKey());
            int expectedStorage = resource.isPresent() ? 5 : data.length <= 512 ? 1 : data.length <= 131072 ? 2 : 3;
            assertEquals(expectedStorage, header.getStorageType(), e.getKey());
            assertArrayEquals(data, header.getDataForkThreadRecord().orElseThrow().readThreadData(), e.getKey());
            assertEquals(resource.isPresent(), header.getResourceForkThreadRecord().isPresent());
            if (resource.isPresent()) {
                assertArrayEquals(resource.get(), header.getResourceForkThreadRecord().orElseThrow().readThreadData());
            }
            for (ThreadRecord thread : header.getThreadRecords()) {
                if (thread.getThreadKind() == ThreadKind.DATA_FORK || thread.getThreadKind() == ThreadKind.RESOURCE_FORK) {
                    assertEquals(NufxCrc16.compute(0xffff, thread.readThreadData()), thread.getThreadCrc());
                    anyCompressed |= thread.getThreadFormat() == ThreadFormat.DYNAMIC_LZW2;
                    if (compression == Compression.NONE) {
                        assertEquals(ThreadFormat.UNCOMPRESSED, thread.getThreadFormat());
                    }
                }
            }
        }
        assertEquals(compression == Compression.LZW2, anyCompressed);
        assertRecordHeaderCrcs(shk);
    }

    /// Recompute each record's header CRC independently of the writer's own bookkeeping.
    private static void assertRecordHeaderCrcs(byte[] archive) {
        int offset = 48;
        for (long r = 0; r < dword(archive, 8); r++) {
            assertEquals(0x4e, archive[offset] & 0xff);
            int threads = (int) dword(archive, offset + 10);
            int attributeCount = word(archive, offset + 6);
            int headerLength = attributeCount + word(archive, offset + attributeCount - 2) + 16 * threads;
            assertEquals(word(archive, offset + 4), NufxCrc16.update(0, archive, offset + 6, headerLength - 6));
            int next = offset + headerLength;
            for (int t = 0; t < threads; t++) {
                next += (int) dword(archive, offset + attributeCount + 16 * t + 12);
            }
            offset = next;
        }
        assertEquals(archive.length, offset);
    }

    @Test
    public void datesAreStoredAsNufxTimeRecords() throws Exception {
        Map<String, FileEntry> files = filesOf(sampleDisk());
        byte[] shk = archive(Map.of("SEEDLING", files.get("SEEDLING")), Compression.NONE);
        int record = 48;
        // created 1993-01-01 08:05:00: second, minute, hour, year-1900, day-1, month-1, 0, weekday (Friday=6)
        assertArrayEquals(new byte[] { 0, 5, 8, 93, 0, 0, 0, 6 }, slice(shk, record + 32, 8));
        // modified 2026-12-31 23:59
        assertArrayEquals(new byte[] { 0, 59, 23, (byte) 126, 30, 11, 0, 5 }, slice(shk, record + 40, 8));
        // archived 2026-12-24 10:30:15, also the master header's created and modified dates
        byte[] archived = { 15, 30, 10, (byte) 126, 23, 11, 0, 5 };
        assertArrayEquals(archived, slice(shk, record + 48, 8));
        assertArrayEquals(archived, slice(shk, 12, 8));
        assertArrayEquals(archived, slice(shk, 20, 8));
        // The upstream reader treats the day and month bytes as one-based (month - 1, day as is),
        // so it reports one month and one day earlier than stored; this records that behavior.
        HeaderBlock header = read(shk).getHeaderBlocks().getFirst();
        assertEquals(new GregorianCalendar(93 + 1900, -1, 0, 8, 5, 0).getTime(), header.getCreateWhen());
    }

    @Test
    public void readsThroughTheShrinkItFileStore() throws Exception {
        Map<String, FileEntry> files = filesOf(sampleDisk());
        byte[] shk = archive(files, Compression.LZW2);
        Source source = DataBufferSource.create(shk, "sample.shk").get();
        List<FileStore> stores = FileStores.inspect(source).fileStores;
        assertEquals(1, stores.size());
        assertInstanceOf(ShrinkitFileStore.class, stores.getFirst());
        List<FileEntry> entries = stores.getFirst().getRootDirectory().getFiles();
        assertEquals(files.size(), entries.size());
        for (FileEntry entry : entries) {
            FileEntry original = files.get(entry.getName());
            assertNotNull(original, entry.getName());
            assertArrayEquals(original.getDataFork().asBytes(), entry.getDataFork().asBytes());
            assertEquals(original.getResourceFork().map(b -> List.of(b.asBytes())).isPresent(),
                    entry.getResourceFork().isPresent());
            entry.getResourceFork().ifPresent(r ->
                    assertArrayEquals(original.getResourceFork().orElseThrow().asBytes(), r.asBytes()));
            assertEquals(original.getProdosAttributes().fileType(), entry.getProdosAttributes().fileType());
            assertEquals(original.getProdosAttributes().auxType(), entry.getProdosAttributes().auxType());
            assertEquals(original.getProdosAttributes().access(), entry.getProdosAttributes().access());
        }
    }

    @Test
    public void unpacksThroughTheShrinkItImport() throws Exception {
        Map<String, FileEntry> files = filesOf(sampleDisk());
        byte[] shk = archive(files, Compression.LZW2);
        Source source = DataBufferSource.create(shk, "sample.shk").get();
        byte[] image = ShrinkItUtilities.unpackSHKFile("sample.po", source, 1600);
        Source imageSource = DataBufferSource.create(image, "sample.po").get();
        FormattedDisk disk = Disks.inspect(imageSource).disks.getFirst();
        Map<String, FileEntry> unpacked = filesOf(disk);
        assertEquals(files.keySet(), unpacked.keySet());
        for (String path : files.keySet()) {
            assertArrayEquals(files.get(path).getDataFork().asBytes(), unpacked.get(path).getDataFork().asBytes(), path);
            assertEquals(files.get(path).getProdosAttributes().fileType(), unpacked.get(path).getProdosAttributes().fileType());
            assertEquals(files.get(path).getProdosAttributes().auxType(), unpacked.get(path).getProdosAttributes().auxType());
        }
        assertArrayEquals(files.get("FORKED").getResourceFork().orElseThrow().asBytes(),
                unpacked.get("FORKED").getResourceFork().orElseThrow().asBytes());
    }

    @Test
    public void binaryIIWrapperIsRead() throws Exception {
        Map<String, FileEntry> files = filesOf(sampleDisk());
        ShrinkitArchiveWriter writer = new ShrinkitArchiveWriter().archiveWhen(ARCHIVED);
        files.forEach((path, entry) -> writer.addFile(ShrinkitArchiveWriter.fromFileEntry(entry, path)));
        byte[] nufx = writer.toNuFX();
        byte[] bxy = writer.toBinaryII("SAMPLE.BXY");
        assertEquals(0, bxy.length % 128);
        assertArrayEquals(new byte[] { 0x0a, 0x47, 0x4c }, slice(bxy, 0, 3));
        assertEquals(0xe0, bxy[4] & 0xff);
        assertEquals(0x8002, word(bxy, 5));
        assertEquals(nufx.length, (bxy[20] & 0xff) | (bxy[21] & 0xff) << 8 | (bxy[22] & 0xff) << 16);
        assertEquals("SAMPLE.BXY", new String(bxy, 24, bxy[23], StandardCharsets.US_ASCII));
        assertEquals(0, bxy[127]);
        assertArrayEquals(nufx, slice(bxy, 128, nufx.length));

        NuFileArchive archive = read(bxy);
        assertEquals(files.size(), archive.getHeaderBlocks().size());
        assertArrayEquals(files.get("TREE").getDataFork().asBytes(),
                archive.getHeaderBlocks().get(2).getDataForkThreadRecord().orElseThrow().readThreadData());
    }

    @Test
    public void lzw2RoundTripsHardCases() throws Exception {
        Random random = new Random(1993);
        List<byte[]> samples = new ArrayList<>();
        samples.add(new byte[] { 0x42 });
        samples.add(new byte[] { (byte) 0xdb, (byte) 0xdb, (byte) 0xdb, 0x01, (byte) 0xdb });
        samples.add(new byte[4096]);                       // exactly one chunk, all one byte
        byte[] escapes = new byte[10_000];
        java.util.Arrays.fill(escapes, (byte) 0xdb);
        samples.add(escapes);
        byte[] mixed = new byte[300_000];                  // text, random chunks and runs: forces
        for (int i = 0; i < mixed.length; i += 4096) {     // table clears and stored chunks
            int kind = (i / 4096) % 5;
            for (int j = i; j < Math.min(mixed.length, i + 4096); j++) {
                mixed[j] = switch (kind) {
                    case 0, 3 -> (byte) "THE QUICK BROWN FOX JUMPS OVER THE LAZY DOG ".charAt((j * 7 + i / 4096) % 44);
                    case 1 -> (byte) random.nextInt(256);
                    case 2 -> (byte) (j / 300);
                    default -> (byte) random.nextInt(16);
                };
            }
        }
        samples.add(mixed);
        byte[] noisy = new byte[200_000];                  // codes up to 12 bits within LZW chunks
        for (int i = 0; i < noisy.length; i++) noisy[i] = (byte) ("ABCDEFGHIJ".charAt(random.nextInt(10)));
        samples.add(noisy);
        samples.add(text(8192));
        for (byte[] sample : samples) {
            ShrinkitArchiveWriter writer = new ShrinkitArchiveWriter().archiveWhen(ARCHIVED);
            writer.addFile(new FileRecord("DATA", 0xe3, 0x06, 0, null, null, sample, null));
            HeaderBlock header = read(writer.toNuFX()).getHeaderBlocks().getFirst();
            ThreadRecord data = header.getDataForkThreadRecord().orElseThrow();
            assertArrayEquals(sample, data.readThreadData(), "sample of " + sample.length);
            assertNull(header.getCreateWhen());
        }
    }

    @Test
    public void compressionIsUsedOnlyWhenSmaller() {
        assertNull(NufxLzw2.compress(new byte[0], 0));
        byte[] random = new byte[5000];
        new Random(5).nextBytes(random);
        assertNull(NufxLzw2.compress(random, 0));
        byte[] compressed = NufxLzw2.compress(text(20_000), 0);
        assertNotNull(compressed);
        assertTrue(compressed.length < 10_000, "text compresses: " + compressed.length);
        assertEquals(0xdb, compressed[1] & 0xff);
    }

    // ---- disk archives ----

    private static byte[] prodosDisk(int size) throws Exception {
        Source source = DataBufferSource.create(size, "disk").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create("disk.po", "DISK.ONE", device)[0];
        addFile(disk, "HELLO", "TXT", 0, 0xe3, text(2000), null);
        return source.readAllBytes().asBytes();
    }

    @ParameterizedTest
    @EnumSource(Compression.class)
    public void diskImagesRoundTrip(Compression compression) throws Exception {
        for (int size : new int[] { DiskConstants.APPLE_140KB_DISK, DiskConstants.APPLE_800KB_DISK }) {
            byte[] blocks = prodosDisk(size);
            byte[] sdk = new ShrinkitArchiveWriter().compression(compression).archiveWhen(ARCHIVED)
                    .addDiskImage("DISK.ONE", ShrinkitArchiveWriter.FILE_SYS_PRODOS, blocks).toNuFX();
            HeaderBlock header = read(sdk).getHeaderBlocks().getFirst();
            assertEquals("DISK.ONE", header.getFilename());
            assertEquals(512, header.getStorageType());
            assertEquals(size / 512, header.getExtraType());
            assertEquals(1, header.getFileSysId());
            ThreadRecord thread = header.findThreadRecord(ThreadKind.DISK_IMAGE).orElseThrow();
            assertEquals(size, thread.getThreadEof());
            assertArrayEquals(blocks, thread.readThreadData());
            assertEquals(NufxCrc16.compute(0xffff, blocks), thread.getThreadCrc());
            assertRecordHeaderCrcs(sdk);

            // AppleCommander opens the archive as the disk itself
            Source source = DataBufferSource.create(sdk, "disk.sdk").get();
            Source unpacked = new ShrinkitSourceFactory().fromSource(source).orElseThrow();
            assertArrayEquals(blocks, unpacked.readAllBytes().asBytes());
            FormattedDisk disk = Disks.inspect(unpacked).disks.getFirst();
            assertEquals("/DISK.ONE/", disk.getDiskName());
            assertArrayEquals(text(2000), filesOf(disk).get("HELLO").getDataFork().asBytes());
        }
    }

    @Test
    public void diskImageMustBeWholeBlocks() {
        assertThrows(IllegalArgumentException.class,
                () -> new ShrinkitArchiveWriter().addDiskImage("X", 1, new byte[100]));
    }

    private static int word(byte[] data, int offset) {
        return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8;
    }

    private static long dword(byte[] data, int offset) {
        return word(data, offset) | (long) word(data, offset + 2) << 16;
    }

    private static byte[] slice(byte[] data, int offset, int length) {
        byte[] out = new byte[length];
        System.arraycopy(data, offset, out, 0, length);
        return out;
    }
}
