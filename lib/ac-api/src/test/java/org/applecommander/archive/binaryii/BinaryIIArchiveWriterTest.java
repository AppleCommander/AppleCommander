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
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/// Binary II files written by [BinaryIIArchiveWriter], read back with [BinaryIIFileStore].
public class BinaryIIArchiveWriterTest {
    private static final Date WHEN = new GregorianCalendar(1991, Calendar.MARCH, 5, 14, 30).getTime();

    private static byte[] pattern(int length) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) data[i] = (byte) (i * 13 + 5);
        return data;
    }

    private static FileRecord file(String path, int type, int aux, byte[] data) {
        return new FileRecord(path, 0xe3, type, aux, WHEN, WHEN, data, null);
    }

    @Test
    public void filesAndFoldersReadBack() {
        byte[] text = "HELLO\r".getBytes(StandardCharsets.US_ASCII);
        byte[] big = pattern(140000);   // a tree file: past 128K, two index blocks and a master
        byte[] binary = pattern(300);
        BinaryIIArchiveWriter writer = new BinaryIIArchiveWriter()
                .addFile(file("README", 0x04, 0x0000, text))
                .addFile(file("game/data/level1", 0x06, 0x2000, binary))
                .addFile(file("GAME/BIG", 0x06, 0x0800, big));
        assertEquals(5, writer.getEntryCount());     // GAME and GAME/DATA are added once
        byte[] b2 = writer.toBinaryII();

        // Headers: README, GAME, GAME/DATA, GAME/DATA/LEVEL1, GAME/BIG; each padded to 128 bytes.
        assertEquals(128 + 128 + 128 + 128 + (128 + 384) + (128 + 140032), b2.length);
        assertEquals(4, b2[127]);                    // files still to follow
        assertEquals(0x0a, b2[0]);
        assertEquals(0x02, b2[18]);
        assertEquals(1, b2[126]);                    // version
        int dir = 256;                               // the GAME folder header
        assertEquals(0x0f, b2[dir + 4]);
        assertEquals(0x0d, b2[dir + 7]);
        assertEquals(0, b2[dir + 20] | b2[dir + 21] | b2[dir + 22]);
        assertEquals("GAME", new String(b2, dir + 24, b2[dir + 23], StandardCharsets.US_ASCII));
        assertEquals(0, b2[b2.length - 140032 - 128 + 127]);     // the last header: none follow
        long needed = (b2[117] & 0xff) | (b2[118] & 0xff) << 8;
        // README 1 + GAME 1 + DATA 1 + LEVEL1 1 + BIG (274 data + 2 index + 1 master) = 281
        assertEquals(281, needed);

        BinaryIIFileStore store = new BinaryIIFileStore(DataBufferSource.create(b2, "test.bny").get());
        List<BinaryIIFileEntry> files = store.getRootDirectory().getTypedFiles(BinaryIIFileEntry.class);
        assertEquals(List.of("README", "GAME/DATA/LEVEL1", "GAME/BIG"),
                files.stream().map(BinaryIIFileEntry::getName).toList());
        assertArrayEquals(text, files.get(0).getDataFork().asBytes());
        assertArrayEquals(binary, files.get(1).getDataFork().asBytes());
        assertArrayEquals(big, files.get(2).getDataFork().asBytes());
        assertEquals(0x06, files.get(1).getFileType());
        assertEquals(0x2000, files.get(1).getAuxType());
        assertEquals(0x03, files.get(2).getStorageType());
        assertEquals(WHEN, files.get(0).getModificationDate());
    }

    @Test
    public void refusesWhatBinaryIICannotHold() {
        BinaryIIArchiveWriter writer = new BinaryIIArchiveWriter();
        FileRecord extended = new FileRecord("TOOL", 0xe3, 0xb3, 0, WHEN, WHEN, pattern(10), pattern(10));
        assertThrows(IllegalArgumentException.class, () -> writer.addFile(extended));
        assertThrows(IllegalArgumentException.class, () -> writer.addFile(file("1NAME", 4, 0, new byte[1])));
        assertThrows(IllegalArgumentException.class, () -> writer.addFile(file("A.NAME.TOO.LONG.X", 4, 0, new byte[1])));
        assertThrows(IllegalArgumentException.class,
                () -> writer.addFile(file("A/".repeat(32) + "B", 4, 0, new byte[1])));
        assertThrows(IllegalStateException.class, writer::toBinaryII);
    }

    /// A header with no data (a folder) used to stop the reader in an endless loop.
    @Test
    @Timeout(10)
    public void readerSkipsHeadersWithNoData() {
        byte[] b2 = new BinaryIIArchiveWriter()
                .addFile(file("DIR/FILE", 0x04, 0, new byte[] { 1, 2, 3 }))
                .toBinaryII();
        assertEquals(128 + 128 + 128, b2.length);
        BinaryIIFileStore store = new BinaryIIFileStore(DataBufferSource.create(b2, "dir.bny").get());
        assertEquals(1, store.getRootDirectory().getFiles().size());
    }
}
