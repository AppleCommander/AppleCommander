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
package io.github.applecommander.acx.converter;

import com.webcodepro.applecommander.storage.DiskConstants;
import org.applecommander.device.TrackSectorNibbleDevice;
import org.applecommander.image.NibbleImage;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine.TypeConversionException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An unrecognized nibble image says why: no standard sectors (as on copy-protected disks), or
 * standard sectors with no catalog. See issue #135.
 */
public class DiskConverterTest {
    @TempDir
    Path work;

    @Test
    public void nibbleImageWithoutStandardSectorsSaysSo() throws IOException {
        byte[] nibbles = new byte[DiskConstants.APPLE_140KB_NIBBLE_DISK];
        new Random(135).nextBytes(nibbles);
        for (int i = 0; i < nibbles.length; i++) {
            nibbles[i] |= (byte) 0x80;      // disk bytes always have the high bit set
        }
        Path image = work.resolve("protected.nib");
        Files.write(image, nibbles);

        String message = unrecognized(image);
        assertTrue(message.contains("not recognized"), message);
        assertTrue(message.contains("do not hold standard 13- or 16-sector data"), message);
    }

    @Test
    public void nibbleImageWithSectorsButNoCatalogSaysSo() throws IOException {
        Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_NIBBLE_DISK, "blank.nib").get();
        TrackSectorNibbleDevice.create(new NibbleImage(source), 16).format();   // every sector zero
        Path image = work.resolve("blank.nib");
        Files.write(image, source.readAllBytes().asBytes());

        String message = unrecognized(image);
        assertTrue(message.contains("not recognized"), message);
        assertTrue(message.contains("no DOS, ProDOS, Pascal or other catalog"), message);
    }

    @Test
    public void otherImagesKeepTheShortMessage() throws IOException {
        Path image = work.resolve("blank.dsk");
        Files.write(image, new byte[DiskConstants.APPLE_140KB_DISK]);

        assertEquals(String.format("Disk '%s' not recognized", image), unrecognized(image));
    }

    private static String unrecognized(Path image) {
        TypeConversionException e = assertThrows(TypeConversionException.class,
                () -> new DiskConverter().convert(image.toString()));
        return e.getMessage();
    }
}
