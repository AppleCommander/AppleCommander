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
package org.applecommander.archive.binaryii;

import org.applecommander.archive.shrinkit.ShrinkitArchiveWriter.FileRecord;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/// Writes Binary II files (`.bny`): each file is a 128-byte header followed by its data,
/// padded to a multiple of 128 bytes, as the Binary II File Type Note ($E0/$8000) lays out.
///
/// - Files keep their ProDOS access, file type, auxiliary type and dates; a path with folders
///   is stored as a ProDOS partial pathname, and each folder is sent first as a header with
///   storage type $0D, file type $0F and no data, so a receiver can create it.
/// - The first header also carries the disk space the whole archive needs, in blocks.
/// - Binary II has no place for a resource fork: an extended file is refused.
/// - Nothing is compressed (no Squeeze), and no file is a phantom.
public class BinaryIIArchiveWriter implements BinaryIIConstants {
    private static final int PRODOS_BLOCK = 512;

    private record Entry(String path, int access, int fileType, int auxType, int storageType,
                         Date created, Date modified, byte[] data) {}

    private final List<Entry> entries = new ArrayList<>();
    private final Set<String> folders = new LinkedHashSet<>();

    /// The number of headers so far, folders included.
    public int getEntryCount() {
        return entries.size();
    }

    /// Add a file. Its path uses "/" between folders; every part must be a ProDOS name
    /// (a letter, then up to 14 letters, digits or periods) and the whole path at most 64
    /// characters. Folders not yet added are added first.
    /// @throws IllegalArgumentException for an extended file or a name Binary II cannot hold
    public BinaryIIArchiveWriter addFile(FileRecord file) {
        Objects.requireNonNull(file);
        if (file.resourceFork() != null) {
            throw new IllegalArgumentException(file.path() + " has a resource fork, which Binary II cannot hold.");
        }
        String path = checkPath(file.path());
        int slash = path.lastIndexOf('/');
        if (slash > 0) {
            addFolders(path.substring(0, slash), file.modified());
        }
        int length = file.dataFork().length;
        int storageType = length <= PRODOS_BLOCK ? 0x01 : length <= 256 * PRODOS_BLOCK ? 0x02 : 0x03;
        entries.add(new Entry(path, file.access(), file.fileType(), file.auxType(), storageType,
                file.created(), file.modified(), file.dataFork()));
        return this;
    }

    private void addFolders(String folderPath, Date when) {
        String[] parts = folderPath.split("/");
        StringBuilder path = new StringBuilder();
        for (String part : parts) {
            if (!path.isEmpty()) path.append('/');
            path.append(part);
            if (folders.add(path.toString())) {
                entries.add(new Entry(path.toString(), 0xe3, 0x0f, 0, 0x0d, when, when, new byte[0]));
            }
        }
    }

    private static String checkPath(String path) {
        String upper = path.toUpperCase(Locale.ROOT);
        if (upper.length() > 64) {
            throw new IllegalArgumentException(path + " is longer than the 64 characters Binary II holds.");
        }
        for (String part : upper.split("/", -1)) {
            if (!part.matches("[A-Z][A-Z0-9.]{0,14}")) {
                throw new IllegalArgumentException(path + " is not a ProDOS path name.");
            }
        }
        return upper;
    }

    /// The Binary II file.
    /// @throws IllegalStateException with no entries, or more than 256 (the count of files
    ///     still to follow is one byte)
    public byte[] toBinaryII() {
        if (entries.isEmpty() || entries.size() > 256) {
            throw new IllegalStateException("A Binary II file holds 1 to 256 entries; this one has " + entries.size());
        }
        long blocksNeeded = 0;
        for (Entry entry : entries) {
            blocksNeeded += blocksUsed(entry);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            out.writeBytes(header(entry, entries.size() - 1 - i, i == 0 ? blocksNeeded : 0));
            out.writeBytes(entry.data());
            int padding = (BLOCK_SIZE - entry.data().length % BLOCK_SIZE) % BLOCK_SIZE;
            out.writeBytes(new byte[padding]);
        }
        return out.toByteArray();
    }

    /// The ProDOS blocks a file takes, index blocks included; a folder takes one.
    private static long blocksUsed(Entry entry) {
        if (entry.storageType() == 0x0d) return 1;
        long dataBlocks = Math.max(1, (entry.data().length + PRODOS_BLOCK - 1) / PRODOS_BLOCK);
        if (dataBlocks == 1) return 1;
        if (dataBlocks <= 256) return dataBlocks + 1;
        return dataBlocks + (dataBlocks + 255) / 256 + 1;
    }

    private static byte[] header(Entry entry, int remaining, long blocksNeeded) {
        byte[] h = new byte[BLOCK_SIZE];
        System.arraycopy(ID_BYTES1, 0, h, ID_BYTES1_OFFSET, ID_BYTES1.length);
        h[ACCESS_CODE] = (byte) entry.access();
        h[FILE_TYPE] = (byte) entry.fileType();
        putWord(h, AUX_TYPE, entry.auxType());
        h[STORAGE_TYPE] = (byte) entry.storageType();
        long blocks = blocksUsed(entry);
        putWord(h, FILE_SIZE, (int) blocks);
        putDate(h, MODIFICATION_DATE, entry.modified());
        putDate(h, CREATION_DATE, entry.created());
        h[ID_BYTES2_OFFSET] = ID_BYTES2[0];
        int eof = entry.data().length;
        h[EOF] = (byte) eof;
        h[EOF + 1] = (byte) (eof >> 8);
        h[EOF + 2] = (byte) (eof >> 16);
        byte[] name = entry.path().getBytes(StandardCharsets.US_ASCII);
        h[FILE_NAME] = (byte) name.length;
        System.arraycopy(name, 0, h, FILE_NAME + 1, name.length);
        putWord(h, GSOS_FILE_SIZE, (int) (blocks >> 16));
        h[GSOS_EOF] = (byte) (eof >>> 24);
        h[117] = (byte) blocksNeeded;            // disk space needed (first header only)
        h[118] = (byte) (blocksNeeded >> 8);
        h[119] = (byte) (blocksNeeded >> 16);
        h[120] = (byte) (blocksNeeded >> 24);
        h[OS_TYPE] = 0x00;                       // ProDOS
        h[VERSION] = 0x01;
        h[REMAINING_FILES] = (byte) remaining;
        return h;
    }

    private static void putWord(byte[] buffer, int offset, int value) {
        buffer[offset] = (byte) value;
        buffer[offset + 1] = (byte) (value >> 8);
    }

    /// A ProDOS date (word) and time (minute, then hour); zero when the date is unknown.
    private static void putDate(byte[] buffer, int offset, Date date) {
        if (date == null) return;
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        int year = calendar.get(Calendar.YEAR) % 100;
        putWord(buffer, offset, (year << 9) | ((calendar.get(Calendar.MONTH) + 1) << 5)
                | calendar.get(Calendar.DAY_OF_MONTH));
        buffer[offset + 2] = (byte) calendar.get(Calendar.MINUTE);
        buffer[offset + 3] = (byte) calendar.get(Calendar.HOUR_OF_DAY);
    }
}
