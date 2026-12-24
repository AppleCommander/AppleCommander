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

import org.applecommander.filestore.FileEntry;
import org.applecommander.shrinkit.ByteConstants;
import org.applecommander.transfer.ProdosAttributes;
import org.applecommander.util.DataBuffer;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/// Writes NuFX (ShrinkIt) archives: file archives (`.shk`, optionally wrapped in Binary II as
/// `.bxy`) and disk archives (`.sdk`).
///
/// Layout, as the NuFX specification (Apple II File Type Note $E0/$8002) describes it:
///
/// - A 48-byte master header: "NuFile" with alternating high bits, its CRC, the record count,
///   creation and modification dates, master version 2, and the archive length.
/// - Per record: a version 3 record header ("NuFX" with alternating high bits, header CRC,
///   attribute count, file system, access, file type, aux type, storage type, dates), then the
///   thread headers (class, format, kind, CRC, EOF, compressed EOF) and the thread data.
/// - Every record carries a filename thread (32 bytes or more, folders separated by "/"), then
///   either a data fork thread and, for extended files, a resource fork thread, or a disk image
///   thread (storage type = block size 512, aux type = block count, blocks in ProDOS order).
/// - Thread CRCs are the CRC-16 of the uncompressed data seeded with $FFFF, as version 3 records
///   require; data threads are LZW/2 compressed when that makes them smaller, unless compression is
///   turned off.
public class ShrinkitArchiveWriter {
    public static final int FILE_SYS_PRODOS = 1;
    public static final int FILE_SYS_DOS33 = 2;
    public static final int BLOCK_SIZE = 512;

    private static final int MASTER_HEADER_LENGTH = 48;
    private static final int MASTER_VERSION = 2;
    private static final int RECORD_VERSION = 3;
    /// Bytes from the start of a record through the filename length field (option list empty),
    /// as ShrinkIt writes it.
    private static final int ATTRIBUTE_COUNT = 60;
    private static final int RECORD_HEADER_LENGTH = 60;
    private static final int THREAD_HEADER_LENGTH = 16;
    private static final int FILENAME_THREAD_SIZE = 32;

    private static final int CLASS_DATA = 2;
    private static final int CLASS_FILENAME = 3;
    private static final int KIND_DATA_FORK = 0;
    private static final int KIND_DISK_IMAGE = 1;
    private static final int KIND_RESOURCE_FORK = 2;
    private static final int FORMAT_UNCOMPRESSED = 0;
    private static final int FORMAT_LZW2 = 3;

    /// Thread compression to use for data, resource and disk image threads.
    public enum Compression {
        /// Store every thread uncompressed (thread format 0).
        NONE,
        /// Use LZW/2 (thread format 3) for threads it makes smaller; store the others uncompressed.
        LZW2
    }

    /// One file to archive. `path` uses "/" between folders and the file name. Dates may be null.
    /// `resourceFork` is null for a standard file; when present the file is an extended file.
    public record FileRecord(String path, int access, int fileType, int auxType, Date created, Date modified,
                             byte[] dataFork, byte[] resourceFork) {
        public FileRecord {
            Objects.requireNonNull(path);
            Objects.requireNonNull(dataFork);
        }
    }

    private interface PendingRecord {
        byte[] build(Date archiveWhen);
    }

    private final List<PendingRecord> records = new ArrayList<>();
    private Compression compression = Compression.LZW2;
    private Date archiveWhen = new Date();
    private char separator = '/';

    /// The folder separator stored in each record: "/" (the default) or ":", which GS/OS
    /// archives use. Paths given to [#addFile] still use "/".
    public ShrinkitArchiveWriter separator(char separator) {
        if (separator != '/' && separator != ':') {
            throw new IllegalArgumentException("separator must be '/' or ':'");
        }
        this.separator = separator;
        return this;
    }

    public ShrinkitArchiveWriter compression(Compression compression) {
        this.compression = Objects.requireNonNull(compression);
        return this;
    }

    /// The time recorded as the archive's creation and modification time and each record's
    /// archived time (defaults to now).
    public ShrinkitArchiveWriter archiveWhen(Date archiveWhen) {
        this.archiveWhen = Objects.requireNonNull(archiveWhen);
        return this;
    }

    public int getRecordCount() {
        return records.size();
    }

    /// Add a file record.
    public ShrinkitArchiveWriter addFile(FileRecord file) {
        records.add(when -> buildFileRecord(file, when));
        return this;
    }

    /// Add a whole disk as a disk image record. `blocks` is the disk in ProDOS block order; its
    /// length must be a multiple of 512.
    public ShrinkitArchiveWriter addDiskImage(String name, int fileSysId, byte[] blocks) {
        Objects.requireNonNull(name);
        if (blocks.length == 0 || blocks.length % BLOCK_SIZE != 0) {
            throw new IllegalArgumentException("A disk image must be a whole number of 512-byte blocks.");
        }
        records.add(when -> buildDiskRecord(name, fileSysId, blocks, when));
        return this;
    }

    /// Build a file record from a file store entry: ProDOS attributes, data fork and (for extended
    /// files) resource fork. `path` is the name to store, with "/" between folders.
    public static FileRecord fromFileEntry(FileEntry entry, String path) {
        ProdosAttributes attributes = entry.getProdosAttributes();
        byte[] data = entry.getDataFork().asBytes();
        byte[] resource = entry.getResourceFork().map(DataBuffer::asBytes).orElse(null);
        return new FileRecord(path, attributes.access(), attributes.fileType(), attributes.auxType(),
                attributes.creation(), attributes.modified(), data, resource);
    }

    /// The archive as a NuFX (`.shk` or `.sdk`) file.
    public byte[] toNuFX() {
        Date when = archiveWhen;
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (PendingRecord record : records) {
            body.writeBytes(record.build(when));
        }
        byte[] header = new byte[MASTER_HEADER_LENGTH];
        System.arraycopy(ByteConstants.NUFILE_ID, 0, header, 0, ByteConstants.NUFILE_ID.length);
        putLong(header, 8, records.size());
        putDate(header, 12, when);
        putDate(header, 20, when);
        putWord(header, 28, MASTER_VERSION);
        putLong(header, 38, MASTER_HEADER_LENGTH + body.size());
        putWord(header, 6, NufxCrc16.update(NufxCrc16.HEADER_SEED, header, 8, MASTER_HEADER_LENGTH - 8));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(header);
        out.writeBytes(body.toByteArray());
        return out.toByteArray();
    }

    /// The archive wrapped in a Binary II file (`.bxy`). `name` is the ProDOS name recorded in the
    /// Binary II header (up to 64 characters).
    public byte[] toBinaryII(String name) {
        byte[] nufx = toNuFX();
        byte[] header = new byte[128];
        header[0] = 0x0a;
        header[1] = 0x47;
        header[2] = 0x4c;
        header[3] = (byte) 0xe3;                 // access
        header[4] = (byte) 0xe0;                 // file type $E0 (LBR)
        putWord(header, 5, 0x8002);              // aux type $8002: ShrinkIt archive
        header[7] = 0x01;                        // storage type
        int blocks = (nufx.length + BLOCK_SIZE - 1) / BLOCK_SIZE;
        putWord(header, 8, blocks);
        putProdosDate(header, 10, archiveWhen);  // modification date and time
        putProdosDate(header, 14, archiveWhen);  // creation date and time
        header[18] = 0x02;                       // Binary II ID byte
        put3(header, 20, nufx.length);
        byte[] nameBytes = name.getBytes(StandardCharsets.US_ASCII);
        int nameLength = Math.min(64, nameBytes.length);
        header[23] = (byte) nameLength;
        System.arraycopy(nameBytes, 0, header, 24, nameLength);
        header[114] = (byte) (blocks >> 16);
        header[116] = (byte) (nufx.length >>> 24);
        putLong(header, 117, nufx.length);      // disk space needed
        header[121] = 0x00;                      // ProDOS
        header[126] = 0x01;                      // Binary II version
        header[127] = 0x00;                      // files to follow
        int padded = (nufx.length + 127) / 128 * 128;
        byte[] out = new byte[128 + padded];
        System.arraycopy(header, 0, out, 0, 128);
        System.arraycopy(nufx, 0, out, 128, nufx.length);
        return out;
    }

    private record Thread(int threadClass, int format, int kind, int crc, long eof, byte[] stored) {}

    private byte[] buildFileRecord(FileRecord file, Date when) {
        List<Thread> threads = new ArrayList<>();
        threads.add(filenameThread(file.path().replace('/', separator)));
        threads.add(dataThread(KIND_DATA_FORK, file.dataFork()));
        int storageType;
        if (file.resourceFork() != null) {
            threads.add(dataThread(KIND_RESOURCE_FORK, file.resourceFork()));
            storageType = 0x05;
        } else if (file.dataFork().length <= BLOCK_SIZE) {
            storageType = 0x01;
        } else if (file.dataFork().length <= 256 * BLOCK_SIZE) {
            storageType = 0x02;
        } else {
            storageType = 0x03;
        }
        return buildRecord(FILE_SYS_PRODOS, separator, file.access(), file.fileType(), file.auxType(), storageType,
                file.created(), file.modified(), when, threads);
    }

    private byte[] buildDiskRecord(String name, int fileSysId, byte[] blocks, Date when) {
        List<Thread> threads = List.of(filenameThread(name), dataThread(KIND_DISK_IMAGE, blocks));
        return buildRecord(fileSysId, separator, 0xe3, 0x00, blocks.length / BLOCK_SIZE, BLOCK_SIZE,
                null, null, when, threads);
    }

    private static Thread filenameThread(String name) {
        byte[] bytes = name.getBytes(StandardCharsets.ISO_8859_1);
        byte[] stored = new byte[Math.max(FILENAME_THREAD_SIZE, bytes.length)];
        System.arraycopy(bytes, 0, stored, 0, bytes.length);
        return new Thread(CLASS_FILENAME, FORMAT_UNCOMPRESSED, 0, 0, bytes.length, stored);
    }

    private Thread dataThread(int kind, byte[] data) {
        int crc = NufxCrc16.compute(NufxCrc16.THREAD_SEED, data);
        if (compression == Compression.LZW2) {
            byte[] compressed = NufxLzw2.compress(data, 0);
            if (compressed != null) {
                return new Thread(CLASS_DATA, FORMAT_LZW2, kind, crc, data.length, compressed);
            }
        }
        return new Thread(CLASS_DATA, FORMAT_UNCOMPRESSED, kind, crc, data.length, data);
    }

    private static byte[] buildRecord(int fileSysId, char separator, int access, int fileType, int auxType, int storageType,
                                      Date created, Date modified, Date archived, List<Thread> threads) {
        int headerLength = RECORD_HEADER_LENGTH + THREAD_HEADER_LENGTH * threads.size();
        byte[] header = new byte[headerLength];
        System.arraycopy(ByteConstants.NUFX_ID, 0, header, 0, ByteConstants.NUFX_ID.length);
        putWord(header, 6, ATTRIBUTE_COUNT);
        putWord(header, 8, RECORD_VERSION);
        putLong(header, 10, threads.size());
        putWord(header, 14, fileSysId);
        putWord(header, 16, separator);
        putLong(header, 18, access);
        putLong(header, 22, fileType);
        putLong(header, 26, auxType);
        putWord(header, 30, storageType);
        putDate(header, 32, created);
        putDate(header, 40, modified);
        putDate(header, 48, archived);
        putWord(header, 56, 0);       // option list size
        putWord(header, 58, 0);       // filename length: the name is in the filename thread
        int offset = RECORD_HEADER_LENGTH;
        for (Thread thread : threads) {
            putWord(header, offset, thread.threadClass());
            putWord(header, offset + 2, thread.format());
            putWord(header, offset + 4, thread.kind());
            putWord(header, offset + 6, thread.crc());
            putLong(header, offset + 8, thread.eof());
            putLong(header, offset + 12, thread.stored().length);
            offset += THREAD_HEADER_LENGTH;
        }
        putWord(header, 4, NufxCrc16.update(NufxCrc16.HEADER_SEED, header, 6, headerLength - 6));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(header);
        for (Thread thread : threads) {
            out.writeBytes(thread.stored());
        }
        return out.toByteArray();
    }

    /// Store a date as a NuFX time record (the IIgs ReadTimeHex layout): second, minute, hour,
    /// year - 1900, day - 1, month - 1, filler, weekday (1 = Sunday). A null date is all zeros.
    static void putDate(byte[] buffer, int offset, Date date) {
        if (date == null) {
            return;
        }
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        buffer[offset] = (byte) calendar.get(Calendar.SECOND);
        buffer[offset + 1] = (byte) calendar.get(Calendar.MINUTE);
        buffer[offset + 2] = (byte) calendar.get(Calendar.HOUR_OF_DAY);
        buffer[offset + 3] = (byte) (calendar.get(Calendar.YEAR) - 1900);
        buffer[offset + 4] = (byte) (calendar.get(Calendar.DAY_OF_MONTH) - 1);
        buffer[offset + 5] = (byte) calendar.get(Calendar.MONTH);
        buffer[offset + 6] = 0;
        buffer[offset + 7] = (byte) calendar.get(Calendar.DAY_OF_WEEK);
    }

    /// Store a ProDOS date and time (4 bytes) for the Binary II header.
    private static void putProdosDate(byte[] buffer, int offset, Date date) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        int year = calendar.get(Calendar.YEAR) % 100;
        int value = (year << 9) | ((calendar.get(Calendar.MONTH) + 1) << 5) | calendar.get(Calendar.DAY_OF_MONTH);
        putWord(buffer, offset, value);
        buffer[offset + 2] = (byte) calendar.get(Calendar.MINUTE);
        buffer[offset + 3] = (byte) calendar.get(Calendar.HOUR_OF_DAY);
    }

    private static void putWord(byte[] buffer, int offset, int value) {
        buffer[offset] = (byte) value;
        buffer[offset + 1] = (byte) (value >> 8);
    }

    private static void put3(byte[] buffer, int offset, int value) {
        putWord(buffer, offset, value);
        buffer[offset + 2] = (byte) (value >> 16);
    }

    private static void putLong(byte[] buffer, int offset, long value) {
        putWord(buffer, offset, (int) value);
        putWord(buffer, offset + 2, (int) (value >> 16));
    }
}
