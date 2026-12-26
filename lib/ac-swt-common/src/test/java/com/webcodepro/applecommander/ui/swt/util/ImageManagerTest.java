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
package com.webcodepro.applecommander.ui.swt.util;

import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageDataProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks the double-size icon artwork and the provider that hands it to SWT.
 * These tests read image data only and need no display.
 */
public class ImageManagerTest {
    static final String[] ICON_NAMES = ImageManager.ICON_NAMES;

    @Test
    public void doubleSizeNameIsAlwaysPng() {
        assertEquals("copy@2x.png", ImageManager.doubleSizeName("copy.gif"));
        assertEquals("disk-optimize@2x.png", ImageManager.doubleSizeName("disk-optimize.png"));
    }

    @ParameterizedTest
    @FieldSource("ICON_NAMES")
    public void everyIconHasDoubleSizeArtwork(String iconName) {
        ImageData normal = ImageManager.readImageData(iconName);
        assertNotNull(normal, iconName);
        ImageData doubled = ImageManager.readImageData(ImageManager.doubleSizeName(iconName));
        assertNotNull(doubled, "missing " + ImageManager.doubleSizeName(iconName));
        assertEquals(normal.width * 2, doubled.width, iconName);
        assertEquals(normal.height * 2, doubled.height, iconName);
    }

    @ParameterizedTest
    @FieldSource("ICON_NAMES")
    public void providerGivesOriginalAt100AndDoubleAt200(String iconName) {
        ImageDataProvider provider = ImageManager.ScaledImageDataProvider.of(iconName);
        assertNotNull(provider, iconName);
        ImageData original = ImageManager.readImageData(iconName);
        assertSamePixels(original, provider.getImageData(100), iconName);
        assertSamePixels(ImageManager.readImageData(ImageManager.doubleSizeName(iconName)),
                provider.getImageData(200), iconName);
        assertEquals(original.width * 2, provider.getImageData(200).width, iconName);
        assertNull(provider.getImageData(150), iconName);
    }

    @Test
    public void logosHaveNoProvider() {
        for (String logo : ImageManager.LOGO_NAMES) {
            assertNull(ImageManager.ScaledImageDataProvider.of(logo), logo);
        }
    }

    static void assertSamePixels(ImageData expected, ImageData actual, String name) {
        assertEquals(expected.width, actual.width, name);
        assertEquals(expected.height, actual.height, name);
        assertEquals(expected.depth, actual.depth, name);
        for (int y = 0; y < expected.height; y++) {
            for (int x = 0; x < expected.width; x++) {
                assertEquals(expected.getPixel(x, y), actual.getPixel(x, y), name + " pixel " + x + "," + y);
                assertEquals(expected.getAlpha(x, y), actual.getAlpha(x, y), name + " alpha " + x + "," + y);
            }
        }
    }
}
