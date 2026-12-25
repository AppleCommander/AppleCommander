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

import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/// Binary II files from DOS 3.3 and Pascal, laid out as the Binary II specification (Apple File
/// Type Note $E0/$8000) describes: the closest ProDOS type at +004, the OS Type at +121 and the
/// native file type at +122.
public class BinaryIINativeTypesTest {
    @Test
    public void nativeTypesAreShownBesideTheProdosType() {
        List<BinaryIIFileEntry> files = read(
            entry("HELLO", 0x06, 0x2000, 0x00, 0x0000),
            entry("DOS.BINARY", 0x06, 0x0803, 0x01, 0x0004),
            entry("LOCKED.TEXT", 0x04, 0x0000, 0x01, 0x0080),
            entry("NEW.A", 0x06, 0x0000, 0x01, 0x0020),
            entry("PASCAL.CODE", 0x02, 0x0000, 0x04, 0x0002));

        assertEquals(List.of("BIN", "BIN", "TXT", "BIN", "PCD"),
            files.stream().map(BinaryIIFileEntry::getFileTypeText).toList());
        assertEquals(List.of("", "$04 (B)", "$80 (*T)", "$20 (A)", "$02"),
            files.stream().map(BinaryIIFileEntry::getNativeFileTypeText).toList());
        assertEquals("DOS 3.3", files.get(1).getOSTypeText());
    }

    private static byte[] entry(String name, int fileType, int auxType, int osType, int nativeType) {
        byte[] data = { 1, 2, 3, 4 };
        byte[] h = new byte[128 + 128];
        h[0] = 0x0a; h[1] = 0x47; h[2] = 0x4c;
        h[3] = (byte) 0xe3;
        h[4] = (byte) fileType;
        h[5] = (byte) auxType;
        h[6] = (byte) (auxType >> 8);
        h[7] = 1;
        h[8] = 1;
        h[18] = 2;
        h[20] = (byte) data.length;
        byte[] nameBytes = name.getBytes(StandardCharsets.US_ASCII);
        h[23] = (byte) nameBytes.length;
        System.arraycopy(nameBytes, 0, h, 24, nameBytes.length);
        h[121] = (byte) osType;
        h[122] = (byte) nativeType;
        h[123] = (byte) (nativeType >> 8);
        h[126] = 1;
        System.arraycopy(data, 0, h, 128, data.length);
        return h;
    }

    private static List<BinaryIIFileEntry> read(byte[]... entries) {
        byte[] all = new byte[entries.length * 256];
        for (int i = 0; i < entries.length; i++) {
            entries[i][127] = (byte) (entries.length - 1 - i);
            System.arraycopy(entries[i], 0, all, i * 256, 256);
        }
        BinaryIIFileStore store = new BinaryIIFileStore(DataBufferSource.create(all, "test.bny").get());
        return store.getRootDirectory().getTypedFiles(BinaryIIFileEntry.class);
    }
}
