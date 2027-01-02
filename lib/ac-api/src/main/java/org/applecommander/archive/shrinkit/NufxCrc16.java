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

/// The CRC-16 that NuFX (ShrinkIt) archives use: polynomial $1021, most significant bit first,
/// no reflection and no final XOR (the "XMODEM" CRC). Header CRCs start at 0; the thread CRC of a
/// version 3 record (CRC of the uncompressed thread data) starts at $FFFF.
public final class NufxCrc16 {
    /// Seed for the master header and record header CRCs.
    public static final int HEADER_SEED = 0x0000;
    /// Seed for the thread CRC of a version 3 record.
    public static final int THREAD_SEED = 0xffff;

    private static final int[] TABLE = new int[256];
    static {
        for (int i = 0; i < 256; i++) {
            int crc = i << 8;
            for (int bit = 0; bit < 8; bit++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
            }
            TABLE[i] = crc & 0xffff;
        }
    }

    private NufxCrc16() {
        // static utility
    }

    /// Continue a CRC over `length` bytes of `data` starting at `offset`.
    public static int update(int crc, byte[] data, int offset, int length) {
        for (int i = offset; i < offset + length; i++) {
            crc = ((crc << 8) ^ TABLE[((crc >> 8) ^ data[i]) & 0xff]) & 0xffff;
        }
        return crc;
    }

    /// Compute a CRC over all of `data` from the given seed.
    public static int compute(int seed, byte[] data) {
        return update(seed, data, 0, data.length);
    }
}
