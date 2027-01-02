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
package io.github.applecommander.acx.command;

import io.github.applecommander.acx.Main;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code acx export --fonts} draws AppleWorks GS graphics text from IIgs fonts on a disk image,
 * in a host folder or in one host file; without it the picture is unchanged.
 */
public class ExportIigsFontsTest {
    private static final int FAMILY = 0x0410, SIZE = 7;
    private static final int TOP = 20, LEFT = 40;

    @TempDir
    Path work;

    @Test
    public void fontsFromADiskAFolderOrAFileDrawTheText() throws Exception {
        Path image = work.resolve("drawing.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "800K", "-n", "TEST"));
        Path drawing = work.resolve("drawing.bin");
        Files.write(drawing, drawing());
        assertEquals(0, run("import", "-d", image.toString(), "--raw", "-t", "DRW", "--aux", "$8010", "-n", "BIRDS",
                drawing.toString()));

        Path fontDisk = work.resolve("fonts.po");
        assertEquals(0, run("create", "-d", fontDisk.toString(), "--prodos", "-s", "800K", "-n", "FONTS"));
        assertEquals(0, run("mkdir", "-d", fontDisk.toString(), "FONTS"));
        Path folder = Files.createDirectories(work.resolve("host-fonts"));
        Path fontFile = folder.resolve("Bird.7");
        Files.write(fontFile, font());
        Files.writeString(folder.resolve("readme.txt"), "not a font");
        assertEquals(0, run("import", "-d", fontDisk.toString(), "--raw", "-t", "FON", "--aux", "0", "--dir", "FONTS",
                "-n", "BIRD.7", fontFile.toString()));

        Path plain = work.resolve("plain.png");
        assertEquals(0, run("export", "-d", image.toString(), "-o", plain.toString(), "BIRDS"));
        assertEquals(640, ImageIO.read(plain.toFile()).getWidth(), "routed to the graphics picture");
        Files.createDirectories(work.resolve("empty"));
        Path again = work.resolve("again.png");
        assertEquals(0, run("export", "-d", image.toString(), "--fonts", work.resolve("empty").toString(),
                "-o", again.toString(), "BIRDS"), "an empty folder is not an error");
        assertArrayEquals(Files.readAllBytes(plain), Files.readAllBytes(again), "no matching font: the stand-in");

        for (Path source : new Path[] { fontDisk, folder, fontFile }) {
            Path out = work.resolve("with-fonts.png");
            assertEquals(0, run("export", "-d", image.toString(), "--fonts", source.toString(), "-o", out.toString(), "BIRDS"));
            assertFalse(Arrays.equals(Files.readAllBytes(plain), Files.readAllBytes(out)), source.toString());
            BufferedImage picture = ImageIO.read(out.toFile());
            // The A's top row is ".#.": black only in its middle column. It starts at the box's
            // left edge, one leading (1) below its top; each line is shown twice.
            for (int line = 0; line < 2; line++) {
                int y = 2 * (TOP + 1) + line;
                assertEquals(0xFFFFFF, picture.getRGB(LEFT, y) & 0xFFFFFF, source.toString());
                assertEquals(0x000000, picture.getRGB(LEFT + 1, y) & 0xFFFFFF, source.toString());
                assertEquals(0xFFFFFF, picture.getRGB(LEFT + 2, y) & 0xFFFFFF, source.toString());
            }
        }

        assertNotEquals(0, run("export", "-d", image.toString(), "--fonts", work.resolve("missing").toString(),
                "-o", plain.toString(), "BIRDS"));
    }

    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }

    /** One text object, "AB" in family $0410 at 7 points, black on white, at (40, 20). */
    private static byte[] drawing() {
        byte[] header = new byte[0x12E];
        header[2] = 0x1A;
        header[3] = 0x01;
        header[0x11B] = 0x01;
        int[] colors = { 0x000, 0xF00, 0x0F0, 0xFFF };
        for (int i = 0; i < 16; i++) putWord(header, 0x38 + 2 * i, colors[i % 4]);
        putWord(header, 0x12C, 1);
        byte[] record = new byte[36];
        record[0] = 8;
        int[] bounds = { TOP, LEFT, TOP + 20, LEFT + 100 };
        for (int i = 0; i < 4; i++) {
            putWord(record, 2 + 2 * i, bounds[i]);
            putWord(record, 18 + 2 * i, bounds[i]);
        }
        putWord(record, 10, 1);		// pen black
        putWord(record, 12, 2);		// fill white
        putWord(record, 26, 1);		// a text block follows
        byte[] text = new byte[7 + 2];
        putWord(text, 0, FAMILY);
        text[3] = SIZE;
        text[7] = 'A';
        text[8] = 'B';
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(header);
        out.writeBytes(record);
        byte[] length = new byte[4];
        putWord(length, 0, text.length);
        out.writeBytes(length);
        out.writeBytes(text);
        return out.toByteArray();
    }

    /** A QuickDraw II font "Bird" with A, B and the missing symbol, each three pixels wide. */
    private static byte[] font() {
        String[] strike = {
            ".#.##.###",
            "#.##.##.#",
            "####.##.#",
            "#.##.##.#",
            "#.###.###",
            ".........",
            ".........",
        };
        int[] locations = { 0, 3, 6, 9 };
        int[] offsetWidths = { 0x0004, 0x0105, 0x0004, 0xFFFF };
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(4);
        out.writeBytes("Bird".getBytes(StandardCharsets.US_ASCII));
        int owTLoc = (26 + 2 * strike.length + 2 * locations.length - 16) / 2;
        for (int w : new int[] { 6, FAMILY, 0, SIZE, 0x0101, 5 }) word(out, w);
        for (int w : new int[] { 0, 'A', 'B', 5, 0, -2, 4, strike.length, owTLoc, 5, 2, 1, 1 }) word(out, w);
        for (String row : strike) {
            int value = 0;
            for (int x = 0; x < row.length(); x++) {
                if (row.charAt(x) == '#') value |= 0x8000 >> x;
            }
            out.write(value >> 8);
            out.write(value & 0xff);
        }
        for (int l : locations) word(out, l);
        for (int w : offsetWidths) word(out, w);
        return out.toByteArray();
    }

    private static void word(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void putWord(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >> 8);
    }
}
