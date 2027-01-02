package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.filters.IigsFontFileFilter.IigsFont;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static com.webcodepro.applecommander.storage.filters.IigsSoundFileFilterTest.prodosFile;
import static org.junit.jupiter.api.Assertions.*;

/** IIgs QuickDraw II fonts ($C8/$0000) show as a specimen; the fonts here are tiny originals built in code. */
public class IigsFontFileFilterTest {
    private static final int BLACK = 0x000000, WHITE = 0xFFFFFF;

    /** Three glyphs three pixels wide: A, B (drawn one pixel right of the pen), C; D is missing. */
    private static final String[] TINY_STRIKE = {
        "#.####.#.###",
        "####..#.##.#",
        "#.###.####.#",
        "...#...#.###",
        "#..###..#...",
    };

    private static byte[] tinyFont() {
        int[] locations = { 0, 3, 6, 9, 9, 12 };
        int[] offsetWidths = { 0x0004, 0x0104, 0x0004, 0xFFFF, 0x0004, 0xFFFF };
        return font("Tiny", 0x0400, 0, 5, 'A', 'D', 4, 0, 4, 1, 1, TINY_STRIKE, 1, locations, offsetWidths);
    }

    @Test
    public void tinyFontIsReadWithItsMetrics() {
        IigsFont font = IigsFontFileFilter.read(tinyFont());

        assertEquals("Tiny", font.name());
        assertEquals(0x0400, font.family());
        assertEquals(5, font.size());
        assertEquals('A', font.firstChar());
        assertEquals('D', font.lastChar());
        assertEquals(4, font.ascent());
        assertEquals(1, font.descent());
        assertEquals(6, font.lineHeight());
        assertTrue(font.has('A'));
        assertFalse(font.has('D'), "$FFFF marks a missing character");
        assertEquals(1, font.origin('B'));
        assertEquals(3, font.imageWidth('C'));
        assertEquals(3, font.imageWidth('D'), "a missing character takes the missing-symbol glyph");
    }

    /**
     * System 6's Times 14 ends its location table three pixels past the strike's width; it
     * was rejected and shown as a hex dump. The pixels past the strike are blank.
     */
    @Test
    public void locationPastTheStrikeEdgeIsAccepted() throws Exception {
        int[] locations = { 0, 3, 6, 9, 9, 19 };
        int[] offsetWidths = { 0x0004, 0x0104, 0x0004, 0xFFFF, 0x000B, 0xFFFF };
        byte[] data = font("Tiny", 0x0400, 0, 5, 'A', 'D', 11, 0, 11, 1, 1, TINY_STRIKE, 1, locations, offsetWidths);
        IigsFont font = IigsFontFileFilter.read(data);
        assertEquals(10, font.imageWidth('D'));
        assertFalse(font.pixel('D', 9, 0), "past the strike's 16 pixels");
        FileEntry entry = prodosFile(0xc8, 0x0000, data);
        assertInstanceOf(IigsFontFileFilter.class, entry.getSuggestedFilter());
        assertTrue(entry.getSuggestedFilter().filter(entry).length > 0);
    }

    @Test
    public void specimenDrawsEveryGlyphFromTheStrike() throws Exception {
        FileEntry entry = prodosFile(0xc8, 0x0000, tinyFont());
        assertInstanceOf(IigsFontFileFilter.class, entry.getSuggestedFilter());
        assertEquals("FONT.png", entry.getSuggestedFilter().getSuggestedFileName(entry));

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(entry.getSuggestedFilter().filter(entry)));
        IigsFont font = IigsFontFileFilter.read(tinyFont());
        IigsFontFileFilter.Layout layout = IigsFontFileFilter.layout(font, 0);
        int s = IigsFontFileFilter.SCALE;

        for (int n = 0; n < 3; n++) {
            int origin = n == 1 ? 1 : 0;
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < 3; x++) {
                    boolean on = TINY_STRIKE[y].charAt(3 * n + x) == '#';
                    int px = layout.penX(n) + (origin + x) * s, py = layout.top(n) + y * s;
                    for (int d = 0; d < s * s; d++) {
                        assertEquals(on ? BLACK : WHITE, image.getRGB(px + d % s, py + d / s) & 0xFFFFFF,
                                "glyph " + (char) ('A' + n) + " column " + x + " row " + y);
                    }
                }
            }
        }
        // D is missing: its cell has no black pixels.
        for (int y = 0; y < 5 * s; y++) {
            for (int x = 0; x < 4 * s; x++) {
                assertEquals(WHITE, image.getRGB(layout.penX(3) + x, layout.top(3) + y) & 0xFFFFFF);
            }
        }
        assertFalse(layout.sample(), "too few characters for the sample line");
        assertTrue(image.getWidth() > 4 * layout.cellWidth() * s, "the caption is wider than the grid");
    }

    @Test
    public void fullFontAddsTheSampleLine() {
        int first = 0x20, last = 0x7E, count = last - first + 1;
        // Every character but the space (no image) is a one-pixel column as tall as the ascent,
        // each in its own column of the strike; the missing-symbol glyph is one more.
        String[] strike = new String[3];
        StringBuilder bar = new StringBuilder("#".repeat(count));
        while (bar.length() % 16 != 0) bar.append('.');
        strike[0] = strike[1] = bar.toString();
        strike[2] = ".".repeat(bar.length());
        int[] locations = new int[count + 2];
        int[] widths = new int[count + 2];
        for (int i = 0; i <= count + 1; i++) {
            locations[i] = Math.max(0, i - 1);
            widths[i] = 0x0002;
        }
        widths[count + 1] = 0xFFFF;
        IigsFont font = IigsFontFileFilter.read(font("Bars", 7, 1, 3, first, last, 2, 0, 2, 1, 0, strike,
                bar.length() / 16, locations, widths));

        BufferedImage image = IigsFontFileFilter.specimen(font);
        IigsFontFileFilter.Layout layout = IigsFontFileFilter.layout(font, 0);
        int s = IigsFontFileFilter.SCALE;

        assertTrue(layout.sample());
        assertEquals(6, layout.rows());
        int pen = layout.gridX() + layout.penInset() * s;
        int top = layout.sampleY() + s;
        assertEquals(BLACK, image.getRGB(pen, top) & 0xFFFFFF, "the T of the sample line");
        assertEquals(WHITE, image.getRGB(pen + s, top) & 0xFFFFFF, "the space after its column");
        assertEquals(WHITE, image.getRGB(pen + 3 * 2 * s, top) & 0xFFFFFF, "the space between words");
        assertEquals(BLACK, image.getRGB(pen + 4 * 2 * s, top) & 0xFFFFFF, "the q of quick");
        assertTrue(image.getHeight() >= top + 3 * s);
    }

    @Test
    public void textSummaryNamesTheFont() {
        IigsFontFileFilter filter = new IigsFontFileFilter(IigsFontFileFilter.Output.TEXT);
        String text = IigsFontFileFilter.summary(IigsFontFileFilter.read(tinyFont()));

        assertTrue(text.contains("Family name: Tiny"));
        assertTrue(text.contains("Family number: $0400 (1024)"));
        assertTrue(text.contains("Size: 5 point"));
        assertTrue(text.contains("Style: plain"));
        assertTrue(text.contains("Characters: $41 to $44 (3 with glyphs)"));
        assertTrue(text.contains("Ascent: 4"));
        assertTrue(text.contains("Descent: 1"));
        assertEquals("bold, underline", IigsFontFileFilter.styleName(5));
        assertNotNull(filter);
    }

    @Test
    public void malformedFontsFallBackToTheirBytes() throws Exception {
        byte[] good = tinyFont();
        for (int length = 0; length < good.length; length++) {
            byte[] piece = Arrays.copyOf(good, length);
            assertDoesNotThrow(() -> IigsFontFileFilter.readOrNull(piece));
        }
        byte[] cut = Arrays.copyOf(good, good.length - 6);
        FileEntry entry = prodosFile(0xc8, 0x0000, cut);
        assertInstanceOf(BinaryFileFilter.class, entry.getSuggestedFilter());
        assertArrayEquals(cut, new IigsFontFileFilter().filter(entry));
        assertEquals(new BinaryFileFilter().getSuggestedFileName(entry), new IigsFontFileFilter().getSuggestedFileName(entry));

        byte[] reversed = good.clone();
        int m = 1 + 4 + 12;
        reversed[m + 2] = 'Z';		// firstChar after lastChar
        assertNull(IigsFontFileFilter.readOrNull(reversed));

        byte[] badLocations = good.clone();
        int locationsAt = m + 26 + 10;
        badLocations[locationsAt + 2] = 20;	// B starts after C
        assertNull(IigsFontFileFilter.readOrNull(badLocations));

        byte[] shortHeader = good.clone();
        shortHeader[5] = 2;			// header of two words
        assertNull(IigsFontFileFilter.readOrNull(shortHeader));
    }

    /** Builds a font file: Pascal-string name, a six-word QuickDraw II header, then the font record and its tables. */
    private static byte[] font(String name, int family, int style, int size, int first, int last, int widMax,
            int kernMax, int rectWidth, int descent, int leading, String[] strike, int rowWords,
            int[] locations, int[] offsetWidths) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(name.length());
        out.writeBytes(name.getBytes(StandardCharsets.US_ASCII));
        int ascent = strike.length - descent;
        int strikeBytes = rowWords * 2 * strike.length;
        int owTLoc = (26 + strikeBytes + 2 * locations.length - 16) / 2;
        for (int w : new int[] { 6, family, style, size, 0x0101, widMax }) word(out, w);
        for (int w : new int[] { 0, first, last, widMax, kernMax, -descent, rectWidth, strike.length, owTLoc,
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
}
