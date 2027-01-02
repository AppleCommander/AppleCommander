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
 * {@code acx export --method awgs-pl-png} draws an AppleWorks GS page layout document as a
 * picture, its text in the IIgs fonts given with {@code --fonts}; the text export is unchanged.
 */
public class ExportPageLayoutPictureTest {
    private static final int FAMILY = 0x0410, SIZE = 7;
    private static final int TOP = 20, LEFT = 40;
    private static final int WIDTH = 200, HEIGHT = 120;

    @TempDir
    Path work;

    @Test
    public void pageLayoutPictureUsesTheFontsAndTheTextExportIsUnchanged() throws Exception {
        Path image = work.resolve("layout.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "800K", "-n", "TEST"));
        Path layout = work.resolve("layout.bin");
        Files.write(layout, layout());
        assertEquals(0, run("import", "-d", image.toString(), "--raw", "-t", "GDP", "--aux", "$8010", "-n", "BIRDS",
                layout.toString()));
        Path folder = Files.createDirectories(work.resolve("host-fonts"));
        Path fontFile = folder.resolve("Bird.7");
        Files.write(fontFile, font());

        Path text = work.resolve("text.txt");
        assertEquals(0, run("export", "-d", image.toString(), "-o", text.toString(), "BIRDS"));
        assertEquals("--- Page 1 ---\nAB\n\n", Files.readString(text), "suggested: the text export");
        Path textWithFonts = work.resolve("text-fonts.txt");
        assertEquals(0, run("export", "-d", image.toString(), "--fonts", folder.toString(), "-o", textWithFonts.toString(), "BIRDS"));
        assertArrayEquals(Files.readAllBytes(text), Files.readAllBytes(textWithFonts), "fonts do not change the text export");

        Path plain = work.resolve("plain.png");
        assertEquals(0, run("export", "-d", image.toString(), "--method", "awgs-pl-png", "-o", plain.toString(), "BIRDS"));
        BufferedImage standIn = ImageIO.read(plain.toFile());
        assertEquals(WIDTH, standIn.getWidth());
        assertEquals(2 * HEIGHT, standIn.getHeight(), "each line shown twice");
        Files.createDirectories(work.resolve("empty"));
        Path again = work.resolve("again.png");
        assertEquals(0, run("export", "-d", image.toString(), "--method", "awgs-pl-png", "--fonts",
                work.resolve("empty").toString(), "-o", again.toString(), "BIRDS"));
        assertArrayEquals(Files.readAllBytes(plain), Files.readAllBytes(again), "no matching font: the stand-in");

        Path withFonts = work.resolve("fonts.png");
        assertEquals(0, run("export", "-d", image.toString(), "--method", "awgs-pl-png", "--fonts", fontFile.toString(),
                "-o", withFonts.toString(), "BIRDS"));
        assertFalse(Arrays.equals(Files.readAllBytes(plain), Files.readAllBytes(withFonts)));
        BufferedImage picture = ImageIO.read(withFonts.toFile());
        // The A's top row is ".#.", at the text rectangle's top left (the frame inset 1 down, 4 across).
        int x = LEFT + 4, y = 2 * (TOP + 1);
        for (int line = 0; line < 2; line++) {
            assertEquals(0xFFFFFF, picture.getRGB(x, y + line) & 0xFFFFFF);
            assertEquals(0x000000, picture.getRGB(x + 1, y + line) & 0xFFFFFF);
            assertEquals(0xFFFFFF, picture.getRGB(x + 2, y + line) & 0xFFFFFF);
        }
    }

    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }

    /** One page holding one text frame with "AB" in family $0410 at 7 points, on a 200 by 120 page. */
    private static byte[] layout() {
        byte[] header = new byte[0x1F2];
        header[2] = 0x1A;
        header[3] = 0x01;
        int[] colors = { 0x000, 0xF00, 0x0F0, 0xFFF };
        for (int i = 0; i < 16; i++) putWord(header, 0x38 + 2 * i, colors[i % 4]);
        putWord(header, 0x11A, 0x770A);
        putWord(header, 0x13A, 1);
        putWord(header, 0x156, HEIGHT);
        putWord(header, 0x158, WIDTH);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(header);
        out.writeBytes(new byte[8]);	// master page A: no objects
        out.writeBytes(new byte[8]);	// master page B
        word(out, 1);					// page 1: one object
        out.writeBytes(new byte[6]);
        byte[] frame = new byte[56];
        frame[8] = 1;
        int[] rect = { TOP, LEFT, TOP + 40, LEFT + 100 };
        for (int i = 0; i < 4; i++) putWord(frame, 16 + 2 * i, rect[i]);
        int[] textRect = { TOP + 1, LEFT + 4, TOP + 39, LEFT + 96 };
        for (int i = 0; i < 4; i++) putWord(frame, 24 + 2 * i, textRect[i]);
        for (int i = 38; i < 46; i++) frame[i] = (byte) 0xFF;	// no next or previous frame
        out.writeBytes(frame);
        byte[] paragraph = { (byte) FAMILY, (byte) (FAMILY >> 8), 0, SIZE, 0, 0, 0, 'A', 'B', 13 };
        word(out, 1);			// one paragraph: block 0, offset 0, top 0, ruler 0, height 8, one line
        for (int w : new int[] { 0, 0, 0, 0, 8, 1 }) word(out, w);
        out.writeBytes(new byte[52]);
        word(out, paragraph.length);
        word(out, 0);
        out.writeBytes(paragraph);
        word(out, 0x770A);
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
