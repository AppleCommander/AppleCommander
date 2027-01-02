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

import static org.junit.jupiter.api.Assertions.*;

/** AppleWorks GS graphics documents ($53/$8010) show as pictures, built from synthetic files. */
public class AppleWorksGSGraphicsFileFilterTest {
    private static final int BLACK = 1, WHITE = 2;
    private static final int WHITE_PIXEL = 3;

    @Test
    public void rectangleIsFilledAndFramedWithThePen() {
        Drawing d = new Drawing(1);
        d.shape(3, 10, 20, 30, 60, BLACK, 4, 1, 2);	// fill: dither value 2

        AppleWorksGSGraphicsFileFilter.Canvas c = render(d);

        assertEquals(0, c.pixel(20, 10), "pen at the top left corner");
        assertEquals(0, c.pixel(21, 15), "pen two pixels wide on the left");
        assertEquals(0, c.pixel(30, 20), "dither value 2, high bits, even column");
        assertEquals(2, c.pixel(31, 20), "dither value 2, low bits, odd column");
        assertEquals(WHITE_PIXEL, c.pixel(60, 20), "the right edge is outside");
        assertEquals(WHITE_PIXEL, c.pixel(5, 5), "the page is white");
        assertEquals(640, c.width);
        assertEquals(200, c.height);
    }

    @Test
    public void paletteNumbersAboveSixteenAreTwoValueCheckerboards() {
        assertEquals(-1, AppleWorksGSGraphicsFileFilter.ditherValue(0, 0, 0));
        assertEquals(0, AppleWorksGSGraphicsFileFilter.ditherValue(BLACK, 5, 5));
        assertEquals(15, AppleWorksGSGraphicsFileFilter.ditherValue(WHITE, 5, 5));
        assertEquals(14, AppleWorksGSGraphicsFileFilter.ditherValue(16, 0, 0));
        // 17 mixes values 0 and 1 in cells two pixels wide and one line high
        assertEquals(0, AppleWorksGSGraphicsFileFilter.ditherValue(17, 0, 0));
        assertEquals(0, AppleWorksGSGraphicsFileFilter.ditherValue(17, 1, 0));
        assertEquals(1, AppleWorksGSGraphicsFileFilter.ditherValue(17, 2, 0));
        assertEquals(1, AppleWorksGSGraphicsFileFilter.ditherValue(17, 0, 1));
        assertEquals(15, AppleWorksGSGraphicsFileFilter.ditherValue(31, 2, 0), "(0,15)");
        assertEquals(1, AppleWorksGSGraphicsFileFilter.ditherValue(32, 0, 0), "(1,2)");
        assertEquals(14, AppleWorksGSGraphicsFileFilter.ditherValue(136, 0, 0), "(14,15)");
        assertEquals(15, AppleWorksGSGraphicsFileFilter.ditherValue(136, 2, 0), "(14,15)");
        assertEquals(-1, AppleWorksGSGraphicsFileFilter.ditherValue(137, 0, 0));
    }

    @Test
    public void groupMembersLinesAndPolygonsAreDrawn() {
        Drawing d = new Drawing(1);
        d.group(2);
        byte[] line = d.shape(2, 50, 100, 51, 141, BLACK, 0, 1, 1);
        putWord(line, 18, 50); putWord(line, 20, 140);	// end v, h
        putWord(line, 22, 50); putWord(line, 24, 100);	// start v, h
        d.write(line);
        byte[] triangle = d.shape(7, 100, 300, 140, 380, BLACK, BLACK, 1, 1);
        putWord(triangle, 26, 1);
        d.write(triangle);
        d.block(polygon(100, 300, 140, 340, 140, 380, 100, 300));
        d.count(1);

        AppleWorksGSGraphicsFileFilter.Canvas c = render(d);

        assertEquals(0, c.pixel(100, 50), "line start");
        assertEquals(0, c.pixel(120, 50), "line middle");
        assertEquals(0, c.pixel(140, 50), "line end");
        assertEquals(WHITE_PIXEL, c.pixel(120, 52));
        assertEquals(0, c.pixel(340, 130), "inside the triangle");
        assertEquals(WHITE_PIXEL, c.pixel(305, 135), "outside the triangle, inside its bounds");
    }

    @Test
    public void bitmapPixelsAreCopiedTwoBitsEach() {
        Drawing d = new Drawing(1);
        byte[] bitmap = d.shape(9, 4, 8, 6, 12, 0, 0, 0, 0);
        putWord(bitmap, 30, 1);
        d.write(bitmap);
        byte[] pixels = new byte[16 + 2];
        putWord(pixels, 6, 1);	// one byte a row
        pixels[16] = (byte) 0b00_01_10_11;
        pixels[17] = (byte) 0b11_10_01_00;
        d.block(pixels);

        AppleWorksGSGraphicsFileFilter.Canvas c = render(d);

        assertArrayEquals(new int[] { 0, 1, 2, 3 }, new int[] { c.pixel(8, 4), c.pixel(9, 4), c.pixel(10, 4), c.pixel(11, 4) });
        assertArrayEquals(new int[] { 3, 2, 1, 0 }, new int[] { c.pixel(8, 5), c.pixel(9, 5), c.pixel(10, 5), c.pixel(11, 5) });
    }

    @Test
    public void textIsDrawnInsideItsBoxInThePenColor() {
        Drawing d = new Drawing(1);
        byte[] text = d.shape(8, 20, 40, 32, 140, BLACK, WHITE, 0, 0);
        putWord(text, 26, 1);
        d.write(text);
        byte[] letters = "Chickadee".getBytes(StandardCharsets.US_ASCII);
        byte[] data = new byte[7 + letters.length];
        data[3] = 8;	// size
        System.arraycopy(letters, 0, data, 7, letters.length);
        d.block(data);

        AppleWorksGSGraphicsFileFilter.Canvas c = render(d);

        int inside = 0, outside = 0;
        for (int y = 0; y < c.height; y++) {
            for (int x = 0; x < c.width; x++) {
                if (c.pixel(x, y) != WHITE_PIXEL) {
                    if (x >= 40 && x < 140 && y >= 20 && y < 32) inside++; else outside++;
                }
            }
        }
        assertTrue(inside > 20, "letters inside the box: " + inside);
        assertEquals(0, outside);
    }

    @Test
    public void oversizeTextAndBitmapBoxesAreClippedToTheCanvas() {
        // Bounds from -32768 to 32767 each way: only the part on the canvas is drawn.
        Drawing d = new Drawing(3);
        byte[] text = d.shape(8, 0x8000, 0x8000, 0x7fff, 0x7fff, BLACK, 0, 0, 0);
        putWord(text, 26, 1);
        d.write(text);
        byte[] letters = "Chickadee".getBytes(StandardCharsets.US_ASCII);
        byte[] data = new byte[7 + letters.length];
        data[3] = 8;
        System.arraycopy(letters, 0, data, 7, letters.length);
        d.block(data);
        byte[] bitmap = d.shape(9, 0x8000, 0x8000, 0x7fff, 0x7fff, 0, 0, 0, 0);
        putWord(bitmap, 30, 1);
        d.write(bitmap);
        byte[] pixels = new byte[16 + 2];
        putWord(pixels, 6, 0xffff);	// row bytes
        d.block(pixels);
        byte[] line = d.shape(2, 0, 0, 1, 1, BLACK, 0, 0x7fff, 0x7fff);
        putWord(line, 18, 0); putWord(line, 20, 0); putWord(line, 22, 0); putWord(line, 24, 0);
        d.write(line);

        AppleWorksGSGraphicsFileFilter.Canvas c = render(d);

        assertEquals(4096, c.width);
        assertEquals(4096, c.height);
        assertEquals(0, c.pixel(4095, 4095), "the pen reaches the last pixel");
    }

    @Test
    public void pageGrowsToHoldEveryObject() {
        Drawing d = new Drawing(1);
        d.shape(3, 250, 600, 300, 720, BLACK, BLACK, 1, 1);

        AppleWorksGSGraphicsFileFilter.Canvas c = render(d);

        assertEquals(720, c.width);
        assertEquals(300, c.height);
        assertEquals(0, c.pixel(700, 280));
    }

    @Test
    public void prodosRoutesTheDrawingToThisFilterAsAPicture() throws Exception {
        Drawing d = new Drawing(1);
        d.shape(3, 10, 20, 30, 60, BLACK, BLACK, 1, 1);
        FileEntry entry = prodosFile(0x53, 0x8010, d.build());

        assertInstanceOf(AppleWorksGSGraphicsFileFilter.class, entry.getSuggestedFilter());
        assertEquals("BIRDS.png", entry.getSuggestedFilter().getSuggestedFileName(entry));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(entry.getSuggestedFilter().filter(entry)));
        assertEquals(640, image.getWidth());
        assertEquals(400, image.getHeight(), "each line shown twice");
        assertEquals(0x000000, image.getRGB(30, 41) & 0xffffff);
        assertEquals(0xffffff, image.getRGB(30, 100) & 0xffffff);
        assertFalse(prodosFile(0x53, 0x0000, new byte[600]).getSuggestedFilter() instanceof AppleWorksGSGraphicsFileFilter);
    }

    @Test
    public void damagedFileIsRefusedByTheReaderAndShownAsBytes() throws Exception {
        Drawing d = new Drawing(2);	// claims two objects, holds one
        d.shape(3, 10, 20, 30, 60, BLACK, BLACK, 1, 1);
        byte[] file = d.build();

        assertThrows(IllegalArgumentException.class, () -> AppleWorksGSGraphicsFileFilter.read(file));
        FileEntry entry = prodosFile(0x53, 0x8010, file);
        assertArrayEquals(new BinaryFileFilter().filter(entry), new AppleWorksGSGraphicsFileFilter().filter(entry));
    }

    // ---- helpers

    private static AppleWorksGSGraphicsFileFilter.Canvas render(Drawing d) {
        return AppleWorksGSGraphicsFileFilter.render(AppleWorksGSGraphicsFileFilter.read(d.build()));
    }

    /** A polygon block: size word, bounds, then v, h points. */
    private static byte[] polygon(int... points) {
        byte[] data = new byte[10 + 2 * points.length];
        putWord(data, 0, data.length);
        for (int i = 0; i < points.length; i++) putWord(data, 10 + 2 * i, points[i]);
        return data;
    }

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

    /** Builds an AppleWorks GS graphics document in the layout the filter documents. */
    private static class Drawing {
        private static final int[] COLORS = { 0x000, 0xF00, 0x0F0, 0xFFF, 0x000, 0x00F, 0xFF0, 0xFFF };
        private final byte[] header = new byte[0x12E];
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        Drawing(int objects) {
            header[2] = 0x1A;
            header[3] = 0x01;
            header[0x11B] = 0x01;
            for (int i = 0; i < 16; i++) putWord(header, 0x38 + 2 * i, COLORS[i % 8]);
            count(objects);
        }

        void count(int objects) { putWord(header, 0x12C, objects); }

        /** Writes a shape record and returns it; changes to it after this call are not written. */
        byte[] shape(int kind, int top, int left, int bottom, int right, int pen, int fill, int penHeight, int penWidth) {
            byte[] r = record(kind, top, left, bottom, right, pen, fill, penHeight, penWidth);
            if (kind != 2 && kind != 7 && kind != 8 && kind != 9) write(r);
            return r;
        }

        byte[] record(int kind, int top, int left, int bottom, int right, int pen, int fill, int penHeight, int penWidth) {
            byte[] r = new byte[36];
            r[0] = (byte) kind;
            putWord(r, 2, top); putWord(r, 4, left); putWord(r, 6, bottom); putWord(r, 8, right);
            putWord(r, 10, pen); putWord(r, 12, fill); putWord(r, 14, penHeight); putWord(r, 16, penWidth);
            putWord(r, 18, top); putWord(r, 20, left); putWord(r, 22, bottom); putWord(r, 24, right);
            return r;
        }

        void group(int members) {
            write(record(1, 0, 0, 0, 0, 0, 0, 0, 0));
            byte[] count = new byte[2];
            putWord(count, 0, members);
            write(count);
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

    private static void putWord(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >> 8);
    }
}
