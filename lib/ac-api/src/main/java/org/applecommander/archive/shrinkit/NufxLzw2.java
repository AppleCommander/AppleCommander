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

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

/// Compresses thread data in the NuFX "dynamic LZW/2" format (thread format 3), as ShrinkIt
/// writes it:
///
/// - The thread starts with a volume number byte and the run-length escape byte ($DB).
/// - The data is cut into 4096-byte chunks; the last chunk is padded with zeros (the thread's
///   EOF says how much of it is real).
/// - Each chunk is first run-length encoded (`$DB byte count-1`); if that does not make it
///   shorter, the chunk is kept as is and its length is 4096.
/// - The result is LZW compressed with 9 to 12 bit codes, least significant bit first, code
///   $100 clearing the table and $101 being the first free code. The table carries over from one
///   LZW chunk to the next. If LZW does not make a chunk shorter, the chunk is stored without
///   it, which also clears the table.
/// - Each chunk starts with a 16-bit length after run-length encoding, with bit 15 set when LZW
///   is used; an LZW chunk then gives its compressed length, including these four bytes.
public final class NufxLzw2 {
    public static final int CHUNK_SIZE = 4096;
    public static final int RLE_ESCAPE = 0xdb;
    private static final int CLEAR_CODE = 0x100;
    private static final int FIRST_FREE_CODE = 0x101;
    /// The table is cleared before it reaches 4095 entries, so codes never need more than 12 bits.
    private static final int TABLE_LIMIT = 4094;

    private NufxLzw2() {
        // static utility
    }

    /// Compress `data`. Answers null when compression would not make the data smaller (including
    /// empty data); the caller then stores the thread uncompressed.
    public static byte[] compress(byte[] data, int volumeNumber) {
        if (data.length == 0) {
            return null;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(volumeNumber & 0xff);
        out.write(RLE_ESCAPE);
        Encoder encoder = new Encoder();
        for (int offset = 0; offset < data.length; offset += CHUNK_SIZE) {
            byte[] chunk = new byte[CHUNK_SIZE];
            System.arraycopy(data, offset, chunk, 0, Math.min(CHUNK_SIZE, data.length - offset));
            byte[] rle = runLengthEncode(chunk);
            byte[] source = rle.length < CHUNK_SIZE ? rle : chunk;
            byte[] lzw = encoder.encodeChunk(source);
            if (lzw.length + 4 < source.length + 2) {
                writeWord(out, source.length | 0x8000);
                writeWord(out, lzw.length + 4);
                out.writeBytes(lzw);
            } else {
                // Stored without LZW: the reader clears its table, and so must we.
                encoder.reset();
                writeWord(out, source.length);
                out.writeBytes(source);
            }
            if (out.size() >= data.length) {
                return null;
            }
        }
        return out.toByteArray();
    }

    /// Run-length encode one chunk: runs of four or more, and every escape byte, become
    /// `$DB byte count-1` (runs of at most 256).
    static byte[] runLengthEncode(byte[] chunk) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int i = 0;
        while (i < chunk.length) {
            int b = chunk[i] & 0xff;
            int run = 1;
            while (i + run < chunk.length && run < 256 && (chunk[i + run] & 0xff) == b) {
                run++;
            }
            if (run >= 4 || b == RLE_ESCAPE) {
                out.write(RLE_ESCAPE);
                out.write(b);
                out.write(run - 1);
                i += run;
            } else {
                for (int j = 0; j < run; j++) {
                    out.write(b);
                }
                i += run;
            }
        }
        return out.toByteArray();
    }

    private static void writeWord(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    /// LZW state that carries over from one chunk to the next. `decoderSize` follows the table size
    /// the reader has after each code, which decides the code width: the reader widens its codes
    /// as soon as its table holds 2^width - 1 entries.
    private static class Encoder {
        private final Map<Integer, Integer> table = new HashMap<>();
        private int nextCode;
        private int decoderSize;
        private int width;
        private boolean firstCode;
        /// The last code of the previous chunk, whose table entry is completed by the first byte of
        /// the next chunk; -1 when there is none.
        private int pendingCode;
        private BitWriter bits;

        Encoder() {
            reset();
        }

        void reset() {
            table.clear();
            nextCode = FIRST_FREE_CODE;
            decoderSize = FIRST_FREE_CODE;
            width = 9;
            firstCode = true;
            pendingCode = -1;
        }

        byte[] encodeChunk(byte[] source) {
            bits = new BitWriter();
            int w = -1;
            for (byte value : source) {
                int c = value & 0xff;
                if (w == -1) {
                    if (pendingCode >= 0) {
                        addEntry(pendingCode, c);
                        pendingCode = -1;
                    }
                    w = c;
                    continue;
                }
                Integer code = table.get((w << 8) | c);
                if (code != null) {
                    w = code;
                    continue;
                }
                emit(w);
                addEntry(w, c);
                w = c;
            }
            emit(w);
            pendingCode = w;
            return bits.toByteArray();
        }

        private void addEntry(int prefix, int c) {
            if (nextCode >= TABLE_LIMIT) {
                bits.write(CLEAR_CODE, width);
                reset();
                return;
            }
            table.put((prefix << 8) | c, nextCode++);
        }

        private void emit(int code) {
            bits.write(code, width);
            if (firstCode) {
                firstCode = false;
            } else {
                decoderSize++;
                if (decoderSize == (1 << width) - 1) {
                    width++;
                }
            }
        }
    }

    /// Packs codes least significant bit first; the last byte of a chunk is padded with zeros.
    private static class BitWriter {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private int buffer;
        private int count;

        void write(int code, int width) {
            buffer |= code << count;
            count += width;
            while (count >= 8) {
                out.write(buffer & 0xff);
                buffer >>>= 8;
                count -= 8;
            }
        }

        byte[] toByteArray() {
            if (count > 0) {
                out.write(buffer & 0xff);
                buffer = 0;
                count = 0;
            }
            return out.toByteArray();
        }
    }
}
