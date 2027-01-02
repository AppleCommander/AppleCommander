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
package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static com.webcodepro.applecommander.storage.filters.IigsSoundFileFilterTest.prodosFile;
import static org.junit.jupiter.api.Assertions.*;

/**
 * AppleWorks GS graphics text drawn from a QuickDraw II font the caller supplies, and the font
 * library's lookup. The font and the drawings are tiny originals built in code.
 */
public class AppleWorksGSGraphicsFontTest {
    private static final int BLACK = 1, WHITE = 2;
    private static final int BLACK_PIXEL = 0, WHITE_PIXEL = 3;
    private static final int FAMILY = 0x0410, SIZE = 7;
    private static final int TOP = 20, LEFT = 40, BOTTOM = 40, RIGHT = 140;
    /** The first line's top: one leading (1) below the box's top, so its baseline is leading + ascent. */
    private static final int FIRST = 1;

    /**
     * Glyphs A (3 wide, advance 4), B (3 wide, drawn one pixel right of the pen, advance 5) and
     * the missing symbol (a 3 by 5 frame, advance 4). Ascent 5, descent 2.
     */
    private static final String[] STRIKE = {
        ".#.##.###",
        "#.##.##.#",
        "####.##.#",
        "#.##.##.#",
        "#.###.###",
        ".........",
        ".........",
    };

    @Test
    public void plainTextIsDrawnFromTheGlyphBitmaps() {
        AppleWorksGSGraphicsFileFilter.Canvas c = render("ABC", 0, library(birdFont(0)));

        boolean[][] expected = new boolean[BOTTOM - TOP][RIGHT - LEFT];
        glyph(expected, 'A', 0, FIRST);			// the pen starts at the left edge
        glyph(expected, 'B', 4 + 1, FIRST);		// B's image starts one pixel right of the pen
        glyph(expected, 'C', 4 + 5, FIRST);		// C is not in the font: the missing symbol
        assertBox(expected, c);
    }

    @Test
    public void linesAreTheFontsLineHeightApart() {
        AppleWorksGSGraphicsFileFilter.Canvas c = render("A\rB", 0, library(birdFont(0)));

        boolean[][] expected = new boolean[BOTTOM - TOP][RIGHT - LEFT];
        glyph(expected, 'A', 0, FIRST);
        glyph(expected, 'B', 1, FIRST + 5 + 2 + 1);	// ascent + descent + leading
        assertBox(expected, c);
    }

    @Test
    public void boldDrawsEachGlyphAgainOnePixelRightAndWidensTheAdvance() {
        AppleWorksGSGraphicsFileFilter.Canvas c = render("AB", 1, library(birdFont(0)));

        boolean[][] expected = new boolean[BOTTOM - TOP][RIGHT - LEFT];
        glyph(expected, 'A', 0, FIRST);
        glyph(expected, 'A', 1, FIRST);
        glyph(expected, 'B', 5 + 1, FIRST);
        glyph(expected, 'B', 5 + 2, FIRST);
        assertBox(expected, c);
    }

    @Test
    public void underlineRunsUnderTheWholeAdvanceOnTheSecondRowBelowTheBaseline() {
        AppleWorksGSGraphicsFileFilter.Canvas c = render("AB", 4, library(birdFont(0)));

        boolean[][] expected = new boolean[BOTTOM - TOP][RIGHT - LEFT];
        glyph(expected, 'A', 0, FIRST);
        glyph(expected, 'B', 5, FIRST);
        for (int x = 0; x < 4 + 5; x++) expected[FIRST + 5 + 1][x] = true;
        assertBox(expected, c);
    }

    @Test
    public void italicShiftsRowsAboveTheBaselineRight() {
        AppleWorksGSGraphicsFileFilter.Canvas c = render("A", 2, library(birdFont(0)));

        // A's top row (four rows above the baseline row) moves two pixels; its bottom row stays.
        assertEquals(BLACK_PIXEL, c.pixel(LEFT + 1 + 2, TOP + FIRST));
        assertEquals(WHITE_PIXEL, c.pixel(LEFT + 1, TOP + FIRST));
        assertEquals(BLACK_PIXEL, c.pixel(LEFT, TOP + FIRST + 4));
        assertEquals(BLACK_PIXEL, c.pixel(LEFT + 2, TOP + FIRST + 4));
    }

    @Test
    public void outlineDrawsAroundTheLettersAndLeavesThemBlank() {
        AppleWorksGSGraphicsFileFilter.Canvas c = render("A", 8, library(birdFont(0)));

        assertEquals(WHITE_PIXEL, c.pixel(LEFT, TOP + FIRST + 1), "a glyph pixel is left blank");
        assertEquals(BLACK_PIXEL, c.pixel(LEFT, TOP + FIRST), "the pixel above it is drawn");
        assertEquals(BLACK_PIXEL, c.pixel(LEFT + 1, TOP + FIRST + 3), "the hole in the A is next to its pixels");
        assertEquals(WHITE_PIXEL, c.pixel(LEFT, TOP + FIRST + 6), "two rows under the A is clear");

        AppleWorksGSGraphicsFileFilter.Canvas shadow = render("A", 16, library(birdFont(0)));
        assertEquals(BLACK_PIXEL, shadow.pixel(LEFT, TOP + FIRST + 6), "a shadow reaches one row further down");
        assertEquals(WHITE_PIXEL, shadow.pixel(LEFT, TOP + FIRST + 1));
    }

    @Test
    public void aStoredStyledFontIsUsedAsItIs() {
        IigsFontLibrary fonts = library(birdFont(0));
        fonts.add(font("Bird", FAMILY, 1, SIZE, BOLD_STRIKE));	// a bold font of its own

        AppleWorksGSGraphicsFileFilter.Canvas c = render("A", 1, fonts);

        boolean[][] expected = new boolean[BOTTOM - TOP][RIGHT - LEFT];
        expected[FIRST][0] = expected[FIRST][1] = expected[FIRST][2] = true;	// its A is a solid top bar, not smeared
        assertBox(expected, c);
    }

    @Test
    public void oversizeTextBoxIsClippedToTheCanvas() {
        // Bounds from -32768 to 32767 each way: only the part on the canvas is drawn.
        Drawing d = new Drawing();
        byte[] record = d.record(8, 0x8000, 0x8000, 0x7fff, 0x7fff, BLACK, WHITE);
        putWord(record, 26, 1);
        d.write(record);
        byte[] data = new byte[7 + 1];
        putWord(data, 0, FAMILY);
        data[2] = 8;	// outline, so the whole mask is visited
        data[3] = (byte) SIZE;
        data[7] = 'A';
        d.block(data);

        AppleWorksGSGraphicsFileFilter.Canvas c = AppleWorksGSGraphicsFileFilter.render(
                AppleWorksGSGraphicsFileFilter.read(d.build()), library(birdFont(0)));

        assertEquals(4096, c.width);
        assertEquals(WHITE_PIXEL, c.pixel(0, 0), "the box's letters are far above and left of the canvas");
    }

    @Test
    public void withoutAMatchingFontTheStandInIsUnchanged() throws Exception {
        Drawing d = textDrawing("AB", 0, SIZE);
        FileEntry entry = prodosFile(0x53, 0x8010, d.build());
        byte[] standIn = new AppleWorksGSGraphicsFileFilter().filter(entry);

        assertArrayEquals(standIn, new AppleWorksGSGraphicsFileFilter(null).filter(entry));
        assertArrayEquals(standIn, new AppleWorksGSGraphicsFileFilter(new IigsFontLibrary()).filter(entry));
        IigsFontLibrary otherSize = library(font("Bird", FAMILY, 0, SIZE + 1, STRIKE));
        assertArrayEquals(standIn, new AppleWorksGSGraphicsFileFilter(otherSize).filter(entry), "sizes are not scaled");
        IigsFontLibrary otherFamily = library(font("Wren", FAMILY + 1, 0, SIZE, STRIKE));
        assertArrayEquals(standIn, new AppleWorksGSGraphicsFileFilter(otherFamily).filter(entry));

        assertFalse(java.util.Arrays.equals(standIn, new AppleWorksGSGraphicsFileFilter(library(birdFont(0))).filter(entry)),
                "with the font the picture changes");
    }

    @Test
    public void libraryMatchesFamilySizeAndTheLargestPartOfTheStyle() throws Exception {
        IigsFontLibrary fonts = new IigsFontLibrary();
        assertFalse(fonts.add(new byte[] { 1, 2, 3 }), "not a font");
        assertTrue(fonts.add(birdFont(0)));
        assertTrue(fonts.add(font("Bird", FAMILY, 2, SIZE, STRIKE)));	// italic
        assertEquals(2, fonts.size());

        assertEquals(0, fonts.find(FAMILY, SIZE, 0).orElseThrow().style());
        assertEquals(0, fonts.find(FAMILY, SIZE, 1).orElseThrow().style(), "bold is drawn on the plain font");
        assertEquals(2, fonts.find(FAMILY, SIZE, 3).orElseThrow().style(), "bold italic uses the italic font");
        assertTrue(fonts.find(FAMILY, SIZE + 1, 0).isEmpty());
        assertTrue(fonts.find(FAMILY + 1, SIZE, 0).isEmpty());
        assertEquals(FAMILY, fonts.find("BIRD", SIZE, 0).orElseThrow().family(), "names ignore case");
    }

    @Test
    public void libraryReadsTheFontFilesOnADisk() throws Exception {
        var source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "new-disk").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create("t.po", "TEST", device)[0];
        DirectoryEntry system = disk.createDirectory("SYSTEM");
        DirectoryEntry folder = system.createDirectory("FONTS");
        file(folder, "BIRD.7", 0xc8, 0x0000, birdFont(0));
        file(folder, "NOTES", 0x04, 0x0000, birdFont(0));		// a font's bytes, but a text file
        file(folder, "DAMAGED", 0xc8, 0x0000, new byte[] { 4, 'B', 'i', 'r', 'd' });

        IigsFontLibrary fonts = new IigsFontLibrary();
        assertEquals(1, fonts.addAll(disk));
        assertTrue(fonts.find(FAMILY, SIZE, 0).isPresent());
    }

    // ---- helpers

    /** The bold variant's strike: A is a solid three-pixel bar on top. */
    private static final String[] BOLD_STRIKE = {
        "###.#.###",
        ".........",
        ".........",
        ".........",
        ".........",
        ".........",
        ".........",
    };

    private static byte[] birdFont(int style) {
        return font("Bird", FAMILY, style, SIZE, STRIKE);
    }

    private static IigsFontLibrary library(byte[]... fontFiles) {
        IigsFontLibrary fonts = new IigsFontLibrary();
        for (byte[] f : fontFiles) assertTrue(fonts.add(f));
        return fonts;
    }

    private static AppleWorksGSGraphicsFileFilter.Canvas render(String text, int style, IigsFontLibrary fonts) {
        return AppleWorksGSGraphicsFileFilter.render(AppleWorksGSGraphicsFileFilter.read(textDrawing(text, style, SIZE).build()), fonts);
    }

    private static Drawing textDrawing(String text, int style, int size) {
        Drawing d = new Drawing();
        byte[] record = d.record(8, TOP, LEFT, BOTTOM, RIGHT, BLACK, WHITE);
        putWord(record, 26, 1);
        d.write(record);
        byte[] letters = text.getBytes(StandardCharsets.US_ASCII);
        byte[] data = new byte[7 + letters.length];
        putWord(data, 0, FAMILY);
        data[2] = (byte) style;
        data[3] = (byte) size;
        System.arraycopy(letters, 0, data, 7, letters.length);
        d.block(data);
        return d;
    }

    /** Marks a glyph's pixels in the expected box, the image starting at column x, line top y. */
    private static void glyph(boolean[][] expected, char c, int x, int y) {
        int start = switch (c) { case 'A' -> 0; case 'B' -> 3; default -> 6; };
        for (int row = 0; row < STRIKE.length; row++) {
            for (int column = 0; column < 3; column++) {
                if (STRIKE[row].charAt(start + column) == '#') expected[y + row][x + column] = true;
            }
        }
    }

    /** Every pixel of the text box is the pen (black) where expected and the fill (white) elsewhere. */
    private static void assertBox(boolean[][] expected, AppleWorksGSGraphicsFileFilter.Canvas c) {
        for (int y = 0; y < BOTTOM - TOP; y++) {
            for (int x = 0; x < RIGHT - LEFT; x++) {
                assertEquals(expected[y][x] ? BLACK_PIXEL : WHITE_PIXEL, c.pixel(LEFT + x, TOP + y),
                        "box column " + x + " row " + y);
            }
        }
        for (int y = 0; y < c.height; y++) {
            for (int x = 0; x < c.width; x++) {
                if (x < LEFT || x >= RIGHT || y < TOP || y >= BOTTOM) {
                    assertEquals(WHITE_PIXEL, c.pixel(x, y), "outside the box at " + x + "," + y);
                }
            }
        }
    }

    private static void file(DirectoryEntry folder, String name, int filetype, int auxtype, byte[] data) throws Exception {
        ProdosFileEntry entry = (ProdosFileEntry) folder.createFile();
        entry.setFilename(name);
        entry.setFiletype(ProdosFormatDisk.getFiletype(filetype));
        entry.setFileData(data);
        entry.setAuxiliaryType(auxtype);
    }

    /**
     * Builds a font file with characters A and B and the missing symbol, from a strike nine
     * pixels wide (three glyphs of three): Pascal-string name, a six-word QuickDraw II header,
     * then the font record (ascent 5, descent 2, leading 1, kernMax 0) and its tables.
     */
    static byte[] font(String name, int family, int style, int size, String[] strike) {
        int[] locations = { 0, 3, 6, 9 };
        int[] offsetWidths = { 0x0004, 0x0105, 0x0004, 0xFFFF };
        int descent = 2, leading = 1, rowWords = 1;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(name.length());
        out.writeBytes(name.getBytes(StandardCharsets.US_ASCII));
        int ascent = strike.length - descent;
        int strikeBytes = rowWords * 2 * strike.length;
        int owTLoc = (26 + strikeBytes + 2 * locations.length - 16) / 2;
        for (int w : new int[] { 6, family, style, size, 0x0101, 5 }) word(out, w);
        for (int w : new int[] { 0, 'A', 'B', 5, 0, -descent, 4, strike.length, owTLoc,
                ascent, descent, leading, rowWords }) word(out, w);
        for (String row : strike) {
            for (int b = 0; b < rowWords * 2; b++) {
                int value = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int x = b * 8 + bit;
                    if (x < row.length() && row.charAt(x) == '#') value |= 0x80 >> bit;
                }
                out.write(value);
            }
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

    /** A one-object AppleWorks GS graphics document in the layout the filter documents. */
    private static class Drawing {
        private final byte[] header = new byte[0x12E];
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        Drawing() {
            header[2] = 0x1A;
            header[3] = 0x01;
            header[0x11B] = 0x01;
            int[] colors = { 0x000, 0xF00, 0x0F0, 0xFFF };
            for (int i = 0; i < 16; i++) putWord(header, 0x38 + 2 * i, colors[i % 4]);
            putWord(header, 0x12C, 1);
        }

        byte[] record(int kind, int top, int left, int bottom, int right, int pen, int fill) {
            byte[] r = new byte[36];
            r[0] = (byte) kind;
            putWord(r, 2, top); putWord(r, 4, left); putWord(r, 6, bottom); putWord(r, 8, right);
            putWord(r, 10, pen); putWord(r, 12, fill);
            putWord(r, 18, top); putWord(r, 20, left); putWord(r, 22, bottom); putWord(r, 24, right);
            return r;
        }

        void write(byte[] bytes) { body.writeBytes(bytes); }

        void block(byte[] data) {
            byte[] length = new byte[4];
            putWord(length, 0, data.length);
            write(length);
            write(data);
        }

        byte[] build() {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(header);
            out.writeBytes(body.toByteArray());
            return out.toByteArray();
        }
    }
}
