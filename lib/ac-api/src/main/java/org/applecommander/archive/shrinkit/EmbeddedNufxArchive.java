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

import org.applecommander.shrinkit.ByteConstants;
import org.applecommander.shrinkit.CRC16;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;

import java.util.Optional;
import java.util.OptionalInt;

/// Finds a NuFX (ShrinkIt) archive that does not start at the beginning of a file, such as
/// the archive in a GS/ShrinkIt self-extracting archive (.sea). A .sea is a GS/OS load file
/// (the extractor) with the archive after it; NufxLib expects the master header at offset
/// $2EE5 (12,005), but the search here does not depend on that offset.
///
/// A candidate must be a believable master header and archive, so random bytes containing
/// "NuFile" do not match:
/// - the 6-byte "NuFile" signature (alternating low and high ASCII),
/// - a master header CRC-16 over bytes +8 to +47 that matches the one stored at +6,
/// - a master version of 1 or later (version 0 has no archive length), and
/// - an archive length (+38) that reaches the end of the file, allowing for up to 511 bytes
///   of zero padding (Binary II and transfer padding), measured either from the signature
///   or from the start of the file.
///
/// Only the first [#SEARCH_LIMIT] bytes are searched.
public final class EmbeddedNufxArchive {
    /// How far into a file the master header may start.
    public static final int SEARCH_LIMIT = 64 * 1024;
    /// Size of the NuFX master header block.
    public static final int MASTER_HEADER_SIZE = 48;
    /// Most zero bytes allowed after the end of the archive.
    public static final int MAX_TRAILING_PADDING = 511;

    private EmbeddedNufxArchive() {
        // static methods only
    }

    /// Find the offset of a valid NuFX master header after the start of the file.
    public static OptionalInt find(Source source) {
        int size = source.getSize();
        if (size < MASTER_HEADER_SIZE + 1) {
            return OptionalInt.empty();
        }
        int length = Math.min(size, SEARCH_LIMIT + MASTER_HEADER_SIZE);
        byte[] data = source.readBytes(0, length).asBytes();
        byte[] id = ByteConstants.NUFILE_ID;
        for (int offset = 1; offset + MASTER_HEADER_SIZE <= length; offset++) {
            if (data[offset] == id[0] && matches(data, offset, id) && isValid(source, data, offset)) {
                return OptionalInt.of(offset);
            }
        }
        return OptionalInt.empty();
    }

    /// A source holding just the archive, from its master header to the end of the file.
    public static Optional<Source> extract(Source source) {
        OptionalInt offset = find(source);
        if (offset.isEmpty()) {
            return Optional.empty();
        }
        int start = offset.getAsInt();
        byte[] archive = source.readBytes(start, source.getSize() - start).asBytes();
        return Optional.of(DataBufferSource.create(archive, source.getName()).get());
    }

    private static boolean matches(byte[] data, int offset, byte[] marker) {
        for (int i = 0; i < marker.length; i++) {
            if (data[offset + i] != marker[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValid(Source source, byte[] data, int offset) {
        CRC16 crc = new CRC16();
        crc.update(data, offset + 8, MASTER_HEADER_SIZE - 8);
        if ((int) crc.getValue() != unsignedShort(data, offset + 6)) {
            return false;
        }
        if (unsignedShort(data, offset + 28) < 1) {
            return false;
        }
        long masterEof = unsignedShort(data, offset + 38) | ((long) unsignedShort(data, offset + 40) << 16);
        if (masterEof < MASTER_HEADER_SIZE) {
            return false;
        }
        return reachesEnd(source, offset + masterEof) || reachesEnd(source, masterEof);
    }

    /// True when the archive ends at the end of the file, or only zero bytes follow it.
    private static boolean reachesEnd(Source source, long end) {
        long trailing = source.getSize() - end;
        if (trailing < 0 || trailing > MAX_TRAILING_PADDING) {
            return false;
        }
        if (trailing == 0) {
            return true;
        }
        byte[] padding = source.readBytes((int) end, (int) trailing).asBytes();
        for (byte b : padding) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    private static int unsignedShort(byte[] data, int offset) {
        return (data[offset] & 0xff) | ((data[offset + 1] & 0xff) << 8);
    }
}
