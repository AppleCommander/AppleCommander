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

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** AppleWorks GS page layout documents ($54/$8010) show as text, built from synthetic files. */
public class AppleWorksGSPageLayoutFileFilterTest {
    private static final long NONE = 0xFFFFFFFFL;

    @Test
    public void framesPageNumbersDatesAndPicturesInPageOrder() throws Exception {
        Layout l = new Layout(2);
        l.page();	// master A: empty, left out
        l.page(Layout.object(2));	// master B: a page number
        l.page(Layout.object(6), Layout.text(NONE, NONE, story("Chickadee", "At the feeder")), Layout.object(3));
        l.page(Layout.picture(pictureOf(10, 4)));

        assertEquals("""
                --- Master page B ---
                [page number]

                --- Page 1 ---
                Chickadee
                At the feeder

                [date]

                --- Page 2 ---
                [picture 10 by 4]

                """, text(l.build()));
    }

    @Test
    public void styleChangesAreDroppedAndMacintoshCharactersKept() throws Exception {
        byte[] paragraph = paragraph(new byte[] { 'C', 'a', 'f', (byte) 0x8E, 2, 1, ' ', 1, 4, 0, 'b', 3, 18, 'a', 4, 5, 'y', 9, '!' });
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.text(NONE, NONE, storyOf(List.of(paragraph))));

        assertEquals("--- Page 1 ---\nCafé bay\t!\n\n", text(l.build()));
    }

    @Test
    public void linkedFramesShowTheStoryOnce() throws Exception {
        Layout l = new Layout(2);
        l.page();
        l.page();
        l.page(Layout.text(0x00030000L, NONE, story("One story", "over two pages")));
        l.page(Layout.text(NONE, 0x00020000L, null));

        assertEquals("--- Page 1 ---\nOne story\nover two pages\n\n--- Page 2 ---\n", text(l.build()));
    }

    @Test
    public void paragraphsInSeveralBlocksAndRulers() throws Exception {
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        word(s, 3);
        entry(s, 1, 0, 0);	// paragraph 1 is in block 1
        entry(s, 0, 0, 1);
        entry(s, 0, paragraph("Wren".getBytes(StandardCharsets.US_ASCII)).length, 0);
        s.writeBytes(new byte[2 * 52]);
        block(s, concat(paragraph("Wren".getBytes(StandardCharsets.US_ASCII)), paragraph("Robin".getBytes(StandardCharsets.US_ASCII))));
        block(s, paragraph("Finch".getBytes(StandardCharsets.US_ASCII)));
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.text(NONE, NONE, s.toByteArray()));

        assertEquals("--- Page 1 ---\nFinch\nWren\nRobin\n\n", text(l.build()));
    }

    @Test
    public void prodosRoutesTheLayoutToThisFilter() throws Exception {
        Layout l = new Layout(1);
        l.page();
        l.page();
        l.page(Layout.text(NONE, NONE, story("Finch")));
        FileEntry entry = prodosFile(0x54, 0x8010, l.build());

        assertInstanceOf(AppleWorksGSPageLayoutFileFilter.class, entry.getSuggestedFilter());
        assertEquals("BIRDS.txt", entry.getSuggestedFilter().getSuggestedFileName(entry));
        assertFalse(prodosFile(0x54, 0x0000, new byte[600]).getSuggestedFilter() instanceof AppleWorksGSPageLayoutFileFilter);
    }

    @Test
    public void damagedFileIsRefusedAndShownAsBytes() throws Exception {
        Layout l = new Layout(2);	// claims two pages, holds one
        l.page();
        l.page();
        l.page(Layout.object(2));
        byte[] file = l.build();

        assertThrows(IllegalArgumentException.class, () -> AppleWorksGSPageLayoutFileFilter.read(file));
        FileEntry entry = prodosFile(0x54, 0x8010, file);
        assertArrayEquals(new BinaryFileFilter().filter(entry), new AppleWorksGSPageLayoutFileFilter().filter(entry));
    }

    // ---- helpers

    private static String text(byte[] file) throws Exception {
        FileEntry entry = prodosFile(0x54, 0x8010, file);
        return new String(entry.getSuggestedFilter().filter(entry), StandardCharsets.UTF_8);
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

    /** A paragraph: font family, style, size, color, reserved word, the text, a carriage return. */
    private static byte[] paragraph(byte[] text) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        word(p, 3);
        p.write(0); p.write(12); p.write(0);
        word(p, 0);
        p.writeBytes(text);
        p.write(13);
        return p.toByteArray();
    }

    private static byte[] story(String... paragraphs) {
        List<byte[]> list = new ArrayList<>();
        for (String s : paragraphs) list.add(paragraph(s.getBytes(Charset.forName("x-MacRoman"))));
        return storyOf(list);
    }

    /** A story of paragraphs in one text block, all with ruler 0. */
    private static byte[] storyOf(List<byte[]> paragraphs) {
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        word(s, paragraphs.size());
        int offset = 0;
        for (byte[] p : paragraphs) {
            entry(s, 0, offset, 0);
            offset += p.length;
        }
        s.writeBytes(new byte[52]);
        block(s, concat(paragraphs.toArray(new byte[0][])));
        return s.toByteArray();
    }

    private static void entry(ByteArrayOutputStream s, int block, int offset, int ruler) {
        word(s, block); word(s, offset); word(s, 0); word(s, ruler); word(s, 12); word(s, 1);
    }

    private static void block(ByteArrayOutputStream s, byte[] bytes) {
        dword(s, bytes.length);
        s.writeBytes(bytes);
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.writeBytes(p);
        return out.toByteArray();
    }

    /** A QuickDraw II picture holding one 640-mode pixel image. */
    private static byte[] pictureOf(int width, int height) {
        int rowBytes = 8;
        byte[] raw = new byte[58 + rowBytes * height];
        raw[0] = (byte) 0x80;
        raw[10] = 0x11; raw[11] = (byte) 0x82; raw[12] = 0x01; raw[14] = 10; raw[24] = (byte) 0x90; raw[26] = (byte) 0x80;
        raw[30] = (byte) rowBytes;
        raw[36] = (byte) height;	// bounds: top 0, left 0, bottom, right
        raw[38] = (byte) width;
        return raw;
    }

    /** Builds a page layout document in the layout the filter documents. */
    private static class Layout {
        private final byte[] header = new byte[0x1F2];
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        Layout(int pages) {
            header[2] = 0x1A;
            header[3] = 0x01;
            header[0x11A] = 0x0A;
            header[0x11B] = 0x77;
            header[0x13A] = (byte) pages;
        }

        /** A page record and its objects. */
        void page(byte[]... objects) {
            word(body, objects.length);
            body.writeBytes(new byte[6]);
            for (byte[] o : objects) body.writeBytes(o);
        }

        static byte[] object(int kind) {
            byte[] r = new byte[56];
            r[8] = (byte) kind;
            return r;
        }

        static byte[] text(long next, long previous, byte[] story) {
            byte[] r = object(1);
            putDword(r, 38, next);
            putDword(r, 42, previous);
            return story == null ? r : concat(r, story);
        }

        static byte[] picture(byte[] picture) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(object(9));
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

    private static void putDword(byte[] data, int offset, long value) {
        for (int i = 0; i < 4; i++) data[offset + i] = (byte) (value >> (8 * i));
    }

    private static void word(ByteArrayOutputStream out, int value) {
        out.write(value);
        out.write(value >> 8);
    }

    private static void dword(ByteArrayOutputStream out, long value) {
        word(out, (int) value);
        word(out, (int) (value >> 16));
    }
}
