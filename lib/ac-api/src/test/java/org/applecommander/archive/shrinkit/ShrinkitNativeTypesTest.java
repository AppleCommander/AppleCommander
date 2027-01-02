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

import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/// Records from file systems other than ProDOS, laid out as the NuFX file type note and the NuFX
/// Addendum describe what GS/ShrinkIt writes: the ProDOS-equivalent type in `file_type`, the
/// source file system in `file_sys_id`, and for HFS the Finder type and creator in the option list.
public class ShrinkitNativeTypesTest {
    @Test
    public void typesAreShownForEveryFileSystem() {
        List<ShrinkitFileEntry> files = read(
            record("HELLO", 1, '/', 0x06, 0x2000, null),
            record("DOS.PROGRAM", 2, '\0', 0x06, 0x0803, null),
            record("Read Me", 6, ':', 0x04, 0x0000, finderInfo("TEXT", "ttxt")));

        assertEquals("BIN", files.get(0).getFileTypeText());
        assertEquals("BIN", files.get(1).getFileTypeText());
        assertEquals("TXT", files.get(2).getFileTypeText());
    }

    @Test
    public void fileSystemsAreNamedByTheirIds() {
        List<ShrinkitFileEntry> files = read(
            record("A", 1, '/', 0x04, 0, null),
            record("B", 2, '\0', 0x04, 0, null),
            record("C", 4, '\0', 0x04, 0, null),
            record("D", 5, ':', 0x04, 0, null),
            record("E", 6, ':', 0x04, 0, null));

        assertEquals(List.of("ProDOS/SOS", "DOS 3.3", "Apple II Pascal", "Macintosh MFS", "Macintosh HFS"),
            files.stream().map(ShrinkitFileEntry::getFileSysIdText).toList());
    }

    @Test
    public void macTypeAndCreatorComeFromTheOptionList() {
        byte[] noCreator = finderInfo("TEXT", "\0\0\0\0");
        List<ShrinkitFileEntry> files = read(
            record("Read Me", 6, ':', 0x04, 0x0000, finderInfo("TEXT", "ttxt")),
            record("COPIED", 1, '/', 0x04, 0x0000, finderInfo("PICT", "8BIM")),
            record("PLAIN", 1, '/', 0x04, 0x0000, null),
            record("EMPTY", 6, ':', 0x04, 0x0000, noCreator),
            record("DOS", 2, '\0', 0x04, 0x0000, finderInfo("TEXT", "ttxt")));

        assertEquals("TEXT/ttxt", files.get(0).getMacTypeCreatorText());
        assertEquals("PICT/8BIM", files.get(1).getMacTypeCreatorText());
        assertEquals("", files.get(2).getMacTypeCreatorText());
        assertEquals("", files.get(3).getMacTypeCreatorText());
        assertEquals("", files.get(4).getMacTypeCreatorText());
    }

    /// The 36-byte option list GS/OS returns for an HFS file: FInfo first (type, creator, ...),
    /// zeros, and the last four bytes 02 00 00 00.
    private static byte[] finderInfo(String type, String creator) {
        byte[] list = new byte[36];
        System.arraycopy((type + creator).getBytes(StandardCharsets.ISO_8859_1), 0, list, 0, 8);
        list[32] = 2;
        return list;
    }

    /// A version 3 record with no threads; the name is in the old filename field.
    private static byte[] record(String name, int fileSysId, char separator, int fileType, int auxType,
                                 byte[] optionList) {
        byte[] nameBytes = name.getBytes(StandardCharsets.ISO_8859_1);
        int optionLength = optionList == null ? 0 : optionList.length;
        int attribCount = 58 + 2 + optionLength;
        byte[] h = new byte[attribCount + nameBytes.length];
        h[0] = 0x4e; h[1] = (byte) 0xf5; h[2] = 0x46; h[3] = (byte) 0xd8;
        h[6] = (byte) attribCount;
        h[8] = 3;
        h[14] = (byte) fileSysId;
        h[16] = (byte) separator;
        h[18] = (byte) 0xe3;
        h[22] = (byte) fileType;
        h[26] = (byte) auxType;
        h[27] = (byte) (auxType >> 8);
        h[30] = 1;
        h[56] = (byte) optionLength;
        if (optionList != null) {
            System.arraycopy(optionList, 0, h, 58, optionLength);
        }
        h[attribCount - 2] = (byte) nameBytes.length;
        System.arraycopy(nameBytes, 0, h, attribCount, nameBytes.length);
        return h;
    }

    private static List<ShrinkitFileEntry> read(byte[]... records) {
        int length = 48;
        for (byte[] r : records) length += r.length;
        byte[] archive = new byte[length];
        byte[] id = { 0x4e, (byte) 0xf5, 0x46, (byte) 0xe9, 0x6c, (byte) 0xe5 };
        System.arraycopy(id, 0, archive, 0, id.length);
        archive[8] = (byte) records.length;
        archive[28] = 2;
        archive[38] = (byte) length;
        archive[39] = (byte) (length >> 8);
        int offset = 48;
        for (byte[] r : records) {
            System.arraycopy(r, 0, archive, offset, r.length);
            offset += r.length;
        }
        ShrinkitFileStore store = new ShrinkitFileStore(DataBufferSource.create(archive, "test.shk").get());
        return store.getRootDirectory().getTypedFiles(ShrinkitFileEntry.class);
    }
}
