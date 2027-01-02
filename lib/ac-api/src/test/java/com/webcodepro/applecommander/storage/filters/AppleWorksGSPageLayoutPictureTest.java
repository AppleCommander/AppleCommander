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

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AppleWorks GS page layout documents drawn as pictures, with text from a QuickDraw II font the
 * caller supplies. The font and the documents are tiny originals built in code.
 */
public class AppleWorksGSPageLayoutPictureTest {
    private static final long NONE = 0xFFFFFFFFL;
    private static final int BLACK = 0, WHITE = 3;
    private static final int FAMILY = 0x0410, SIZE = 7;
    private static final int PAGE_WIDTH = 200, PAGE_HEIGHT = 120;
    /** The frame used by most tests and the rectangle its text is set in (inset 1 down, 4 across). */
    private static final int TOP = 20, LEFT = 40, BOTTOM = 60, RIGHT = 140;
    private static final int TEXT_TOP = 21, TEXT_LEFT = 44;
    private static final int LINE = 5 + 2 + 1;	// ascent + descent + leading

    /**
     * Glyphs, each in a strike seven rows high (ascent 5, descent 2): the space (no image,
     * advance 3), 1 and 2 (advance 4), A (advance 4), B (drawn one pixel right of the pen,
     * advance 5) and the missing symbol (advance 4).
     */
    private static final Map<Integer, Glyph> GLYPHS = new TreeMap<>(Map.of(
            (int) ' ', new Glyph(0, 3, new String[] { "", "", "", "", "", "", "" }),
            (int) '1', new Glyph(0, 4, new String[] { ".#.", "##.", ".#.", ".#.", "###", "...", "..." }),
            (int) '2', new Glyph(0, 4, new String[] { "##.", "..#", ".#.", "#..", "###", "...", "..." }),
            (int) 'A', new Glyph(0, 4, new String[] { ".#.", "#.#", "###", "#.#", "#.#", "...", "..." }),
            (int) 'B', new Glyph(1, 5, new String[] { "##.", "#.#", "##.", "#.#", "##.", "...", "..." })));
    private static final Glyph MISSING = new Glyph(0, 4, new String[] { "###", "#.#", "#.#", "#.#", "###", "...", "..." });

    record Glyph(int origin, int advance, String[] rows) {
        int width() { return rows[0].length(); }
    }

    @Test
    public void textIsDrawnFromTheSuppliedFont() {
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, RIGHT, NONE, NONE, story(paragraph("ABC"))));

        var c = render(l, library(birdFont(0)));

        boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        int x = TEXT_LEFT;
        x = glyph(expected, 'A', x, TEXT_TOP);
        x = glyph(expected, 'B', x, TEXT_TOP);
        glyph(expected, 'C', x, TEXT_TOP);	// not in the font: the missing symbol
        assertPage(expected, c, 0);
    }

    @Test
    public void linesBreakAtSpacesInsideTheTextRectangle() {
        // "AB AB " is 4+5+3+4+5 = 21 pixels before its last space, the third AB would end at 33.
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, LEFT + 33, NONE, NONE, story(paragraph("AB AB AB"))));

        var c = render(l, library(birdFont(0)));

        boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        text(expected, "AB AB ", TEXT_LEFT, TEXT_TOP);
        text(expected, "AB", TEXT_LEFT, TEXT_TOP + LINE);
        assertPage(expected, c, 0);
    }

    @Test
    public void rulersAlignIndentAndSetTabStops() {
        int width = RIGHT - 4 - TEXT_LEFT;	// 92
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM + 20, RIGHT, NONE, NONE, story(
                List.of(paragraph("AB"), paragraph("AB"), paragraph("AB"), paragraph("A\tB"), paragraph("AB AB")),
                List.of(ruler(0x21, 0), ruler(0x41, 0), ruler(0x11, 10), ruler(0x11, 0, 30, 0), ruler(0x81, 0)),
                new int[] { 0, 1, 2, 3, 4 })));

        var c = render(l, library(birdFont(0)));

        boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        text(expected, "AB", TEXT_LEFT + (width - 9) / 2, TEXT_TOP);			// centered
        text(expected, "AB", TEXT_LEFT + width - 9, TEXT_TOP + LINE);		// right
        text(expected, "AB", TEXT_LEFT + 10, TEXT_TOP + 2 * LINE);			// first-line indent
        glyph(expected, 'A', TEXT_LEFT, TEXT_TOP + 3 * LINE);
        glyph(expected, 'B', TEXT_LEFT + 30, TEXT_TOP + 3 * LINE);			// left tab stop at 30
        text(expected, "AB AB", TEXT_LEFT, TEXT_TOP + 4 * LINE);			// a paragraph's last line is not widened
        assertPage(expected, c, 0);
    }

    @Test
    public void fullAlignmentWidensTheSpacesOfAllButTheLastLine() {
        // 25 pixels across: "AB AB " is one line (21 to its last letter), "AB" the last.
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, LEFT + 33, NONE, NONE,
                story(List.of(paragraph("AB AB AB")), List.of(ruler(0x81, 0)), new int[] { 0 })));

        var c = render(l, library(birdFont(0)));

        boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        text(expected, "AB", TEXT_LEFT, TEXT_TOP);
        text(expected, "AB", TEXT_LEFT + 9 + 3 + 4, TEXT_TOP);	// the space takes the 4 pixels left over
        text(expected, "AB", TEXT_LEFT, TEXT_TOP + LINE);
        assertPage(expected, c, 0);
    }

    @Test
    public void doubleSpacingAddsTheLineHeightLessTheDescent() {
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, RIGHT, NONE, NONE,
                story(List.of(paragraph("A"), paragraph("B")), List.of(ruler(0x14, 0)), new int[] { 0, 0 })));

        var c = render(l, library(birdFont(0)));

        boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        glyph(expected, 'A', TEXT_LEFT, TEXT_TOP);
        glyph(expected, 'B', TEXT_LEFT, TEXT_TOP + LINE + LINE - 2);
        assertPage(expected, c, 0);
    }

    @Test
    public void aFontWithoutLeadingStillGetsOneUnitOfLeading() {
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, RIGHT, NONE, NONE, story(paragraph("A"), paragraph("B"))));

        var c = render(l, library(font("Bird", FAMILY, 0, SIZE, 0)));

        boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        glyph(expected, 'A', TEXT_LEFT, TEXT_TOP);
        glyph(expected, 'B', TEXT_LEFT, TEXT_TOP + 5 + 2 + 1);	// ascent + descent + at least 1
        assertPage(expected, c, 0);
    }

    @Test
    public void setSpacingMakesEveryLineThatHighButNotLessThanTheFont() {
        // Status $5710: spacing bits 0, bit 14 set, high byte $57 = $40 + 24 - 1. $4910 asks
        // for 10, and $4110 for 2, which is less than the ascent plus descent (7).
        for (int[] c : new int[][] { { 0x5710, 24 }, { 0x4910, 10 }, { 0x4110, 7 } }) {
            Layout l = new Layout(1);
            l.page();
            l.page();
            l.page(Layout.frame(TOP, LEFT, BOTTOM + 20, RIGHT, NONE, NONE,
                    story(List.of(paragraph("A"), paragraph("B")), List.of(ruler(c[0], 0)), new int[] { 0, 0 })));

            var canvas = render(l, library(birdFont(0)));

            boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
            glyph(expected, 'A', TEXT_LEFT, TEXT_TOP);
            glyph(expected, 'B', TEXT_LEFT, TEXT_TOP + c[1]);
            assertPage(expected, canvas, 0);
        }
    }

    @Test
    public void runsChangeStyleAndAStyleIsDrawnOnThePlainFont() {
        // "A", then bold "A": drawn twice, one pixel apart, with an advance one wider; then plain "B".
        byte[] runs = { 'A', 2, 1, 'A', 2, 0, 'B' };
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, RIGHT, NONE, NONE, story(paragraphBytes(runs))));

        var c = render(l, library(birdFont(0)));

        boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        glyph(expected, 'A', TEXT_LEFT, TEXT_TOP);
        glyph(expected, 'A', TEXT_LEFT + 4, TEXT_TOP);
        glyph(expected, 'A', TEXT_LEFT + 5, TEXT_TOP);
        glyph(expected, 'B', TEXT_LEFT + 4 + 5, TEXT_TOP);
        assertPage(expected, c, 0);
    }

    @Test
    public void aStoryFlowsIntoTheLinkedFrameOnTheNextPage() {
        // The first frame's text rectangle is 9 lines high: one 8-line line fits, two do not.
        Layout l = new Layout(2);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, TOP + 11, RIGHT, 0x00030000L, NONE, story(paragraph("A"), paragraph("B"))));
        l.page(Layout.frame(TOP + 30, LEFT, BOTTOM + 30, RIGHT, NONE, 0x00020000L, null));

        var c = render(l, library(birdFont(0)));

        boolean[][] first = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        glyph(first, 'A', TEXT_LEFT, TEXT_TOP);
        assertPage(first, c, 0);
        boolean[][] second = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        glyph(second, 'B', TEXT_LEFT, TEXT_TOP + 30);
        assertPage(second, c, PAGE_HEIGHT + AppleWorksGSPageLayoutPicture.GAP);
        for (int x = 0; x < PAGE_WIDTH; x++) {
            assertEquals(BLACK, c.pixel(x, PAGE_HEIGHT), "the line between the pages");
        }
    }

    @Test
    public void masterPagesAreDrawnUnderEachPageWithItsNumber() {
        Layout l = new Layout(2);
        l.leftAndRightMasters();
        l.page(Layout.pageNumber(10, 10, 30, 40));		// master A: left (even) pages
        l.page(Layout.pageNumber(10, 150, 30, 190));	// master B: right pages
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, RIGHT, NONE, NONE, story(paragraph("A"))));

        var c = render(l, library(birdFont(0)));

        boolean[][] first = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        glyph(first, '1', 150, 10);
        assertPage(first, c, 0);
        boolean[][] second = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        glyph(second, '2', 10, 10);
        glyph(second, 'A', TEXT_LEFT, TEXT_TOP);
        assertPage(second, c, PAGE_HEIGHT + AppleWorksGSPageLayoutPicture.GAP);
    }

    @Test
    public void textPastTheLastFrameIsNotDrawnAndLettersAreClippedToTheFrame() {
        Layout l = new Layout(1);
        l.page();
        l.page();
        // Room for one line; the second paragraph is left out. The frame is 2 pixels wide, so
        // only A's first two columns are inside it.
        l.page(Layout.frame(TOP, LEFT, TOP + 11, LEFT + 2, NONE, NONE, story(paragraph("A"), paragraph("B")),
                TEXT_TOP, LEFT, TOP + 10, LEFT + 20));

        var c = render(l, library(birdFont(0)));

        boolean[][] expected = new boolean[PAGE_HEIGHT][PAGE_WIDTH];
        glyph(expected, 'A', LEFT, TEXT_TOP);
        for (int y = 0; y < PAGE_HEIGHT; y++) expected[y][LEFT + 2] = false;
        assertPage(expected, c, 0);
    }

    @Test
    public void picturesAreCopiedClippedToTheirRectangle() {
        // A 6 by 2 pixel image (values 0 1 2 3 0 1 / 3 2 1 0 3 2) in a 4 by 2 rectangle.
        byte[] picture = pictureOf(6, 2, new int[][] { { 0, 1, 2, 3, 0, 1 }, { 3, 2, 1, 0, 3, 2 } });
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.picture(70, 30, 72, 34, picture));

        var c = render(l, null);

        assertEquals(0, c.pixel(30, 70));
        assertEquals(1, c.pixel(31, 70));
        assertEquals(2, c.pixel(32, 70));
        assertEquals(3, c.pixel(33, 70));
        assertEquals(WHITE, c.pixel(34, 70), "clipped to the rectangle");
        assertEquals(2, c.pixel(31, 71));
        assertEquals(WHITE, c.pixel(30, 72));
    }

    @Test
    public void withoutAMatchingFontTheStandInIsDrawn() throws Exception {
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, RIGHT, NONE, NONE, story(paragraph("AB"))));
        FileEntry entry = prodosFile(0x54, 0x8010, l.build());
        byte[] standIn = png(null).filter(entry);

        assertArrayEquals(standIn, png(new IigsFontLibrary()).filter(entry));
        assertArrayEquals(standIn, png(library(font("Bird", FAMILY, 0, SIZE + 1))).filter(entry), "sizes are not scaled");
        assertArrayEquals(standIn, png(library(font("Wren", FAMILY + 1, 0, SIZE))).filter(entry));
        assertFalse(java.util.Arrays.equals(standIn, png(library(birdFont(0))).filter(entry)), "with the font the picture changes");

        var c = render(l, null);
        int inside = 0;
        for (int y = 0; y < PAGE_HEIGHT; y++) {
            for (int x = 0; x < PAGE_WIDTH; x++) {
                boolean inFrame = x >= LEFT && x < RIGHT && y >= TOP && y < BOTTOM;
                if (c.pixel(x, y) == BLACK) {
                    assertTrue(inFrame, "stand-in letters stay in the frame: " + x + "," + y);
                    inside++;
                }
            }
        }
        assertTrue(inside > 10, "the stand-in draws letters");
    }

    @Test
    public void pictureOutputIsAPngOfEveryPageAndTheTextOutputIsUnchanged() throws Exception {
        Layout l = new Layout(2);
        l.page();
        l.page();
        l.page(Layout.frame(TOP, LEFT, BOTTOM, RIGHT, NONE, NONE, story(paragraph("AB"))));
        l.page();
        FileEntry entry = prodosFile(0x54, 0x8010, l.build());

        AppleWorksGSPageLayoutFileFilter filter = png(library(birdFont(0)));
        assertEquals("BIRDS.png", filter.getSuggestedFileName(entry));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(filter.filter(entry)));
        assertEquals(PAGE_WIDTH, image.getWidth());
        assertEquals(2 * (2 * PAGE_HEIGHT + AppleWorksGSPageLayoutPicture.GAP), image.getHeight(), "each line shown twice");
        // A's top row is ".#.", at the text rectangle's top.
        assertEquals(0xFFFFFF, image.getRGB(TEXT_LEFT, 2 * TEXT_TOP) & 0xFFFFFF);
        assertEquals(0x000000, image.getRGB(TEXT_LEFT + 1, 2 * TEXT_TOP) & 0xFFFFFF);
        assertEquals(0x000000, image.getRGB(TEXT_LEFT + 1, 2 * TEXT_TOP + 1) & 0xFFFFFF);

        AppleWorksGSPageLayoutFileFilter text = new AppleWorksGSPageLayoutFileFilter(AppleWorksGSPageLayoutFileFilter.Output.TEXT);
        text.setFonts(library(birdFont(0)));
        assertEquals("--- Page 1 ---\nAB\n\n--- Page 2 ---\n", new String(text.filter(entry), StandardCharsets.UTF_8));
        assertArrayEquals(new AppleWorksGSPageLayoutFileFilter().filter(entry), text.filter(entry));
        assertEquals("BIRDS.txt", text.getSuggestedFileName(entry));
        assertInstanceOf(AppleWorksGSPageLayoutFileFilter.class, entry.getSuggestedFilter());
        assertEquals("BIRDS.txt", entry.getSuggestedFilter().getSuggestedFileName(entry), "suggested stays text");
    }

    @Test
    public void damagedFileIsShownAsBytes() throws Exception {
        Layout l = new Layout(2);	// claims two pages, holds one
        l.page();
        l.page();
        l.page(Layout.pageNumber(10, 10, 30, 40));
        FileEntry entry = prodosFile(0x54, 0x8010, l.build());
        assertArrayEquals(new BinaryFileFilter().filter(entry), png(null).filter(entry));
    }

    // ---- helpers

    private static FileEntry prodosFile(int filetype, int auxtype, byte[] data) throws Exception {
        var source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "new-disk").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create("t.po", "TEST", device)[0];
        ProdosFileEntry entry = (ProdosFileEntry) disk.createFile();
        entry.setFilename("BIRDS");
        entry.setFiletype(ProdosFormatDisk.getFiletype(filetype));
        entry.setFileData(data);
        entry.setAuxiliaryType(auxtype);
        return entry;
    }

    private static AppleWorksGSPageLayoutFileFilter png(IigsFontLibrary fonts) {
        AppleWorksGSPageLayoutFileFilter filter = new AppleWorksGSPageLayoutFileFilter(AppleWorksGSPageLayoutFileFilter.Output.PNG);
        filter.setFonts(fonts);
        return filter;
    }

    private static AppleWorksGSGraphicsFileFilter.Canvas render(Layout l, IigsFontLibrary fonts) {
        return AppleWorksGSPageLayoutPicture.render(AppleWorksGSPageLayoutFileFilter.readDocument(l.build()), fonts);
    }

    private static IigsFontLibrary library(byte[]... fontFiles) {
        IigsFontLibrary fonts = new IigsFontLibrary();
        for (byte[] f : fontFiles) assertTrue(fonts.add(f));
        return fonts;
    }

    private static byte[] birdFont(int style) {
        return font("Bird", FAMILY, style, SIZE);
    }

    /** Marks a glyph's pixels, its image row 0 at line y, the pen at x; returns the next pen position. */
    private static int glyph(boolean[][] expected, char c, int x, int y) {
        Glyph g = GLYPHS.getOrDefault((int) c, MISSING);
        for (int row = 0; row < g.rows().length; row++) {
            for (int column = 0; column < g.rows()[row].length(); column++) {
                if (g.rows()[row].charAt(column) == '#') expected[y + row][x + g.origin() + column] = true;
            }
        }
        return x + g.advance();
    }

    private static void text(boolean[][] expected, String s, int x, int y) {
        for (char c : s.toCharArray()) x = glyph(expected, c, x, y);
    }

    /** Every pixel of the page whose top is at canvas line top is black where expected and white elsewhere. */
    private static void assertPage(boolean[][] expected, AppleWorksGSGraphicsFileFilter.Canvas c, int top) {
        for (int y = 0; y < PAGE_HEIGHT; y++) {
            for (int x = 0; x < PAGE_WIDTH; x++) {
                assertEquals(expected[y][x] ? BLACK : WHITE, c.pixel(x, top + y), "page column " + x + " row " + y);
            }
        }
    }

    /**
     * A QuickDraw II font file with the glyphs above: Pascal-string name, a six-word header,
     * then the font record (ascent 5, descent 2, leading 1), the strike and its tables.
     */
    static byte[] font(String name, int family, int style, int size) {
        return font(name, family, style, size, 1);
    }

    static byte[] font(String name, int family, int style, int size, int leading) {
        int first = ' ', last = 'B', descent = 2, height = 7;
        List<Glyph> order = new ArrayList<>();
        int[] offsetWidths = new int[last - first + 3];
        for (int code = first; code <= last; code++) {
            Glyph g = GLYPHS.get(code);
            if (g == null) {
                offsetWidths[code - first] = 0xFFFF;
            } else {
                order.add(g);
                offsetWidths[code - first] = g.origin() << 8 | g.advance();
            }
        }
        order.add(MISSING);
        offsetWidths[last - first + 1] = MISSING.advance();
        offsetWidths[last - first + 2] = 0xFFFF;
        int[] locations = new int[last - first + 3];
        int column = 0;
        for (int code = first; code <= last + 1; code++) {
            locations[code - first] = column;
            Glyph g = code <= last ? GLYPHS.get(code) : MISSING;
            if (g != null) column += g.width();
        }
        locations[last - first + 2] = column;
        int rowWords = (column + 15) / 16;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(name.length());
        out.writeBytes(name.getBytes(StandardCharsets.US_ASCII));
        int strikeBytes = rowWords * 2 * height;
        int owTLoc = (26 + strikeBytes + 2 * locations.length - 16) / 2;
        for (int w : new int[] { 6, family, style, size, 0x0101, 5 }) word(out, w);
        for (int w : new int[] { 0, first, last, 5, 0, -descent, 5, height, owTLoc,
                height - descent, descent, leading, rowWords }) word(out, w);
        for (int row = 0; row < height; row++) {
            byte[] bits = new byte[rowWords * 2];
            int x = 0;
            for (Glyph g : order) {
                for (int i = 0; i < g.width(); i++, x++) {
                    if (g.rows()[row].charAt(i) == '#') bits[x / 8] |= (byte) (0x80 >> (x % 8));
                }
            }
            out.writeBytes(bits);
        }
        for (int l : locations) word(out, l);
        for (int w : offsetWidths) word(out, w);
        return out.toByteArray();
    }

    /** A paragraph in the test font: family, style 0, size, color 0, reserved word, the text, a return. */
    private static byte[] paragraph(String text) {
        return paragraphBytes(text.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] paragraphBytes(byte[] text) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        word(p, FAMILY);
        p.write(0); p.write(SIZE); p.write(0);
        word(p, 0);
        p.writeBytes(text);
        p.write(13);
        return p.toByteArray();
    }

    private static byte[] story(byte[]... paragraphs) {
        return story(List.of(paragraphs), List.of(new byte[52]), new int[paragraphs.length]);
    }

    /** A story of paragraphs in one text block, each with the ruler of its index in rulerOf. */
    private static byte[] story(List<byte[]> paragraphs, List<byte[]> rulers, int[] rulerOf) {
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        word(s, paragraphs.size());
        int offset = 0;
        for (int i = 0; i < paragraphs.size(); i++) {
            word(s, 0); word(s, offset); word(s, 0); word(s, rulerOf[i]); word(s, LINE); word(s, 1);
            offset += paragraphs.get(i).length;
        }
        for (byte[] r : rulers) s.writeBytes(r);
        ByteArrayOutputStream block = new ByteArrayOutputStream();
        for (byte[] p : paragraphs) block.writeBytes(p);
        dword(s, block.size());
        s.writeBytes(block.toByteArray());
        return s.toByteArray();
    }

    /** A ruler: its status word (alignment and spacing), first-line indent, and tab stops (place, kind pairs). */
    private static byte[] ruler(int status, int indent, int... tabs) {
        byte[] r = new byte[52];
        putWord(r, 0, 1);
        putWord(r, 2, status);
        putWord(r, 6, tabs.length / 2);
        putWord(r, 8, indent);
        for (int i = 0; i < tabs.length; i++) putWord(r, 12 + 2 * i, tabs[i]);
        return r;
    }

    /** A QuickDraw II picture holding one 640-mode pixel image. */
    private static byte[] pictureOf(int width, int height, int[][] values) {
        int rowBytes = 8;
        byte[] raw = new byte[58 + rowBytes * height];
        raw[0] = (byte) 0x80;
        raw[10] = 0x11; raw[11] = (byte) 0x82; raw[12] = 0x01; raw[14] = 10; raw[24] = (byte) 0x90; raw[26] = (byte) 0x80;
        raw[30] = (byte) rowBytes;
        raw[36] = (byte) height;
        raw[38] = (byte) width;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) raw[58 + y * rowBytes + x / 4] |= (byte) (values[y][x] << (6 - 2 * (x % 4)));
        }
        return raw;
    }

    /** Builds a page layout document in the layout the filter documents, on a 200 by 120 page. */
    private static class Layout {
        private final byte[] header = new byte[0x1F2];
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        Layout(int pages) {
            header[2] = 0x1A;
            header[3] = 0x01;
            int[] colors = { 0x000, 0xF00, 0x0F0, 0xFFF };
            for (int i = 0; i < 16; i++) putWord(header, 0x38 + 2 * i, colors[i % 4]);
            header[0x11A] = 0x0A;
            header[0x11B] = 0x77;
            putWord(header, 0x13A, pages);
            putWord(header, 0x156, PAGE_HEIGHT);
            putWord(header, 0x158, PAGE_WIDTH);
        }

        void leftAndRightMasters() {
            putWord(header, 0x138, 1);
        }

        void page(byte[]... objects) {
            word(body, objects.length);
            body.writeBytes(new byte[6]);
            for (byte[] o : objects) body.writeBytes(o);
        }

        static byte[] object(int kind, int top, int left, int bottom, int right) {
            byte[] r = new byte[56];
            r[8] = (byte) kind;
            putWord(r, 16, top); putWord(r, 18, left); putWord(r, 20, bottom); putWord(r, 22, right);
            return r;
        }

        /** A text frame, its text set in the frame inset by 1 down and 4 across. */
        static byte[] frame(int top, int left, int bottom, int right, long next, long previous, byte[] story) {
            return frame(top, left, bottom, right, next, previous, story, top + 1, left + 4, bottom - 1, right - 4);
        }

        static byte[] frame(int top, int left, int bottom, int right, long next, long previous, byte[] story,
                int textTop, int textLeft, int textBottom, int textRight) {
            byte[] r = object(1, top, left, bottom, right);
            putWord(r, 24, textTop); putWord(r, 26, textLeft); putWord(r, 28, textBottom); putWord(r, 30, textRight);
            putDword(r, 38, next);
            putDword(r, 42, previous);
            if (story == null) return r;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(r);
            out.writeBytes(story);
            return out.toByteArray();
        }

        static byte[] pageNumber(int top, int left, int bottom, int right) {
            byte[] r = object(2, top, left, bottom, right);
            putWord(r, 26, FAMILY);
            r[29] = SIZE;
            return r;
        }

        static byte[] picture(int top, int left, int bottom, int right, byte[] picture) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(object(9, top, left, bottom, right));
            dword(out, picture.length);
            out.writeBytes(picture);
            return out.toByteArray();
        }

        byte[] build() {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(header);
            out.writeBytes(body.toByteArray());
            out.write(0x0A);
            out.write(0x77);
            return out.toByteArray();
        }
    }

    private static void putWord(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >> 8);
    }

    private static void putDword(byte[] data, int offset, long value) {
        for (int i = 0; i < 4; i++) data[offset + i] = (byte) (value >> (8 * i));
    }

    private static void word(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void dword(ByteArrayOutputStream out, long value) {
        word(out, (int) value);
        word(out, (int) (value >> 16));
    }
}
