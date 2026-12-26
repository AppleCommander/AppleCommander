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
package org.applecommander.javafx;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JavaFX loads "name@2x.png" in place of "name.png" on a 200% screen when
 * an image is created from a URL, as {@link FxUtils} does. These checks keep
 * that artwork in step with the originals.
 */
public class IconArtworkTest {
    /** Icons smaller than this are shown enlarged on a 200% screen and need double-size art. */
    static final int SHARP_SIZE = 32;
    /** Window icons come in several sizes already and are picked by the platform. */
    static final String WINDOW_ICON_PREFIX = "AppleCommanderIcon";

    @Test
    public void everySmallIconHasDoubleSizeArtwork() throws IOException, URISyntaxException {
        List<String> small = new ArrayList<>();
        for (String name : imageNames()) {
            if (name.endsWith("@2x.png") || !name.endsWith(".png") || name.startsWith(WINDOW_ICON_PREFIX)) continue;
            int[] normal = pngSize(name);
            if (normal[0] >= SHARP_SIZE) continue;
            small.add(name);
            String doubled = doubleSizeName(name);
            assertTrue(imageNames().contains(doubled), "missing " + doubled);
        }
        assertEquals(List.of("minus.png", "plus.png"), small);
    }

    @Test
    public void doubleSizeArtworkIsExactlyTwiceTheOriginal() throws IOException, URISyntaxException {
        for (String name : imageNames()) {
            if (!name.endsWith("@2x.png")) continue;
            String original = name.replace("@2x.png", ".png");
            int[] normal = pngSize(original);
            assertArrayEquals(new int[] { normal[0] * 2, normal[1] * 2 }, pngSize(name), name);
        }
    }

    @Test
    public void doubleSizeArtworkResolvesBesideTheOriginal() {
        for (String name : List.of("plus.png", "minus.png")) {
            // JavaFX derives the @2x URL by inserting "@2x" before the extension.
            assertEquals(FxUtils.imageUrl(name).replace(".png", "@2x.png"), FxUtils.imageUrl(doubleSizeName(name)));
        }
    }

    static String doubleSizeName(String name) {
        return name.replace(".png", "@2x.png");
    }

    static List<String> imageNames() throws IOException, URISyntaxException {
        Path dir = Path.of(Objects.requireNonNull(FxUtils.class.getResource("/images")).toURI());
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    /** Reads width and height from a PNG resource's header. */
    static int[] pngSize(String name) throws IOException {
        try (InputStream stream = FxUtils.class.getResourceAsStream("/images/" + name)) {
            Objects.requireNonNull(stream, () -> "missing /images/" + name);
            byte[] header = stream.readNBytes(24);
            assertEquals(24, header.length, name);
            assertEquals(0x89, header[0] & 0xff, name + " is not a PNG");
            assertEquals("IHDR", new String(header, 12, 4, StandardCharsets.US_ASCII), name);
            ByteBuffer buffer = ByteBuffer.wrap(header);
            return new int[] { buffer.getInt(16), buffer.getInt(20) };
        }
    }
}
