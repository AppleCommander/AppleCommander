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
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

/// The search for a NuFX master header after a self-extractor. The archive is the library's
/// own `tipdisk1.sdk`; the extractor is a synthetic stand-in.
public class EmbeddedNufxArchiveTest {
    /// Where NufxLib expects the archive in a GS/ShrinkIt self-extracting archive.
    static final int SEA_OFFSET = 0x2ee5;

    static byte[] archive() throws IOException {
        return Files.readAllBytes(Path.of("src/test/resources/disks/tipdisk1.sdk"));
    }

    /// A stand-in extractor: an OMF-like segment header (byte count $00002EA2, as the first
    /// bytes NufxLib checks in a GS/ShrinkIt .sea), then filler bytes.
    static byte[] extractor(int length) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) {
            data[i] = (byte) (0x80 | (i * 31));
        }
        byte[] header = { (byte) 0xa2, 0x2e, 0x00, 0x00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 4, 2 };
        System.arraycopy(header, 0, data, 0, header.length);
        return data;
    }

    static byte[] concat(byte[]... parts) {
        int length = Arrays.stream(parts).mapToInt(p -> p.length).sum();
        byte[] result = new byte[length];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, result, offset, part.length);
            offset += part.length;
        }
        return result;
    }

    static Source source(byte[] data) {
        return DataBufferSource.create(data, "test.sea").get();
    }

    @Test
    public void findsTheArchiveAfterASelfExtractor() throws IOException {
        byte[] archive = archive();
        Source sea = source(concat(extractor(SEA_OFFSET), archive));
        assertEquals(OptionalInt.of(SEA_OFFSET), EmbeddedNufxArchive.find(sea));
        Source extracted = EmbeddedNufxArchive.extract(sea).orElseThrow();
        assertArrayEquals(archive, extracted.readAllBytes().asBytes());
    }

    @Test
    public void allowsZeroPaddingAfterTheArchive() throws IOException {
        Source sea = source(concat(extractor(SEA_OFFSET), archive(), new byte[1]));
        assertEquals(OptionalInt.of(SEA_OFFSET), EmbeddedNufxArchive.find(sea));
    }

    @Test
    public void doesNotReportAnArchiveAtTheStartOfTheFile() throws IOException {
        assertTrue(EmbeddedNufxArchive.find(source(archive())).isEmpty());
    }

    @Test
    public void rejectsTheSignatureWithABadCrc() throws IOException {
        byte[] archive = archive();
        archive[6] ^= 0x55;     // the stored master CRC
        assertTrue(EmbeddedNufxArchive.find(source(concat(extractor(SEA_OFFSET), archive))).isEmpty());
    }

    @Test
    public void rejectsRandomBytesContainingTheSignature() {
        byte[] data = extractor(40000);
        System.arraycopy(ByteConstants.NUFILE_ID, 0, data, 5000, ByteConstants.NUFILE_ID.length);
        assertTrue(EmbeddedNufxArchive.find(source(data)).isEmpty());
    }

    @Test
    public void rejectsAnArchiveThatDoesNotReachTheEndOfTheFile() throws IOException {
        // A valid archive inside a larger file, such as a .shk stored on a disk image.
        Source disk = source(concat(extractor(SEA_OFFSET), archive(), extractor(4096)));
        assertTrue(EmbeddedNufxArchive.find(disk).isEmpty());
    }

    @Test
    public void searchesOnlyTheFirst64K() throws IOException {
        Source far = source(concat(extractor(EmbeddedNufxArchive.SEARCH_LIMIT + 1), archive()));
        assertTrue(EmbeddedNufxArchive.find(far).isEmpty());
    }
}
