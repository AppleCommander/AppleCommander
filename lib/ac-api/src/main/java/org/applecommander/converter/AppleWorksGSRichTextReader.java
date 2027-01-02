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
package org.applecommander.converter;

import org.applecommander.converter.RichText.Alignment;
import org.applecommander.converter.RichText.Field;
import org.applecommander.converter.RichText.Paragraph;
import org.applecommander.converter.RichText.Run;
import org.applecommander.converter.RichText.Tab;
import org.applecommander.converter.RichText.TabKind;
import org.applecommander.util.AppleCharacterSet;

import java.util.ArrayList;
import java.util.List;

/// Reads an AppleWorks GS word processor document (GWP, file type $50, auxiliary type
/// $8010) into [RichText], with its formatting.
///
/// The file is a 282-byte document header, 386 bytes of globals, then three chunks: the
/// body, the running header and the running footer. Each chunk is a paragraph count, one
/// 12-byte entry per paragraph (text block, offset, attributes, ruler, height, lines), the
/// 52-byte rulers the entries use, and the text blocks (a long length, then the block). An
/// entry with attributes 1 is a page break and has no text.
///
/// A ruler is the paragraph count, status (justification in the high nibble: $20 center,
/// $40 right, $80 full; spacing in the low three bits: $01 single, $02 one and a half,
/// $04 double; $08 keeps the paragraph on one page), left margin, first-line indent, right
/// margin, tab count, then ten tab stops of a position and a kind ($0000 left, $0001 right,
/// $FFFF decimal). Positions are 640-mode units, 80 per
/// inch. A paragraph starts with its font family word, style, size, color index and a
/// reserved word; in the text, $01 changes the font (a word follows), $02 the style, $03 the
/// size, $04 the color (a byte follows), $05, $06 and $07 are the page number, date and time,
/// and $0D ends the paragraph. Style bits are $01 bold, $02 italic, $04 underline, $08
/// outline, $10 shadow, $40 superscript and $80 subscript. The color index selects one of the
/// 16 QuickDraw II color words (`$0RGB`) at offset 56 of the document header. Text is Mac OS
/// Roman.
///
/// These layout facts are from Apple II File Type Note $50/$8010 (AppleWorks GS Word
/// Processor File) and the CiderPress II AppleWorks GS format notes. The note does not give
/// the ruler's origin on the page, so this reader uses US Letter and puts ruler position zero
/// half an inch from the paper's left edge, which places a new document's 40 and 560 margins
/// one inch from each edge.
///
/// Damaged files do not throw: what was read before the problem is kept, and the problem is
/// added to [RichText#notes()].
public final class AppleWorksGSRichTextReader {
    public static final int HEADER_LENGTH = 282;
    public static final int GLOBALS_LENGTH = 386;
    public static final int RULER_LENGTH = 52;
    public static final int COLOR_TABLE_OFFSET = 56;
    /// Twips per 640-mode ruler unit (80 units per inch).
    public static final int TWIPS_PER_UNIT = RichText.TWIPS_PER_INCH / 80;
    /// Page margin that puts ruler zero half an inch from the paper's edge.
    public static final int PAGE_MARGIN = RichText.TWIPS_PER_INCH / 2;

    private final byte[] data;
    private final RichText doc = new RichText();
    private final int[] palette = new int[16];
    private int pos;

    private AppleWorksGSRichTextReader(byte[] data) {
        this.data = data;
    }

    /// Read a document. Never throws for damaged data.
    public static RichText read(byte[] data) {
        AppleWorksGSRichTextReader reader = new AppleWorksGSRichTextReader(data);
        reader.readDocument();
        return reader.doc;
    }

    private void readDocument() {
        doc.setPage(12240, 15840, PAGE_MARGIN, PAGE_MARGIN);
        if (data.length < HEADER_LENGTH + GLOBALS_LENGTH + 2) {
            doc.notes().add("The file is too short for an AppleWorks GS document.");
            return;
        }
        if (word(2) != HEADER_LENGTH) {
            doc.notes().add(String.format("The header size word is %d, not %d.", word(2), HEADER_LENGTH));
        }
        for (int i = 0; i < 16; i++) {
            palette[i] = RichText.rgbOf(word(COLOR_TABLE_OFFSET + 2 * i));
        }
        int startPage = word(HEADER_LENGTH + 52);
        if (startPage > 0) doc.setFirstPageNumber(startPage);
        pos = HEADER_LENGTH + GLOBALS_LENGTH;
        if (!readChunk("body", doc.body())) return;
        if (!readChunk("header", doc.header())) return;
        readChunk("footer", doc.footer());
        // A header or footer with no text is left out.
        if (isBlank(doc.header())) doc.header().clear();
        if (isBlank(doc.footer())) doc.footer().clear();
    }

    private static boolean isBlank(List<Paragraph> paragraphs) {
        for (Paragraph p : paragraphs) {
            for (Run r : p.runs()) {
                if (r.field() != null || !r.text().isBlank()) return false;
            }
        }
        return true;
    }

    private record Entry(int block, int offset, int attributes, int ruler) {}

    /// Read one chunk; false when it is damaged (what was read is kept).
    private boolean readChunk(String name, List<Paragraph> paragraphs) {
        if (pos + 2 > data.length) {
            doc.notes().add("The " + name + " is missing.");
            return false;
        }
        int count = word(pos);
        pos += 2;
        if (pos + 12L * count > data.length) {
            doc.notes().add("The " + name + " paragraph list runs past the end of the file.");
            return false;
        }
        List<Entry> entries = new ArrayList<>();
        int rulerCount = 0;
        int blockCount = 0;
        for (int i = 0; i < count; i++, pos += 12) {
            Entry e = new Entry(word(pos), word(pos + 2), word(pos + 4), word(pos + 6));
            entries.add(e);
            // A page-break entry names no ruler, but it does name a text block: the blocks
            // are read in order, so every entry counts toward how many follow the rulers.
            if (e.attributes() != 1) {
                rulerCount = Math.max(rulerCount, e.ruler() + 1);
            }
            blockCount = Math.max(blockCount, e.block() + 1);
        }
        rulerCount = Math.max(rulerCount, 1);
        blockCount = Math.max(blockCount, 1);
        if (pos + (long) RULER_LENGTH * rulerCount > data.length) {
            doc.notes().add("The " + name + " rulers run past the end of the file.");
            return false;
        }
        List<Integer> rulers = new ArrayList<>();
        for (int i = 0; i < rulerCount; i++, pos += RULER_LENGTH) {
            rulers.add(pos);
        }
        List<int[]> blocks = new ArrayList<>();      // {start, length}
        for (int i = 0; i < blockCount; i++) {
            if (pos + 4 > data.length) break;
            long length = dword(pos);
            if (length < 0 || pos + 4 + length > data.length) {
                doc.notes().add("A " + name + " text block runs past the end of the file.");
                break;
            }
            blocks.add(new int[] { pos + 4, (int) length });
            pos += 4 + (int) length;
        }
        boolean complete = blocks.size() == blockCount;

        boolean pageBreak = false;
        for (Entry e : entries) {
            if (e.attributes() == 1) {
                pageBreak = true;
                continue;
            }
            if (e.block() >= blocks.size()) {
                doc.notes().add("A " + name + " paragraph is in a missing text block.");
                complete = false;
                break;
            }
            int[] block = blocks.get(e.block());
            if (e.offset() + 7 > block[1]) {
                doc.notes().add("A " + name + " paragraph starts outside its text block.");
                continue;
            }
            paragraphs.add(paragraph(rulers.get(e.ruler()), block[0], block[0] + block[1],
                    block[0] + e.offset(), pageBreak));
            pageBreak = false;
        }
        return complete;
    }

    private Paragraph paragraph(int ruler, int blockStart, int blockEnd, int at, boolean pageBreak) {
        int status = word(ruler + 2);
        Alignment alignment = switch (status & 0xf0) {
            case 0x20 -> Alignment.CENTER;
            case 0x40 -> Alignment.RIGHT;
            case 0x80 -> Alignment.JUSTIFY;
            default -> Alignment.LEFT;
        };
        int spacing = switch (status & 0x07) {
            case 0x02 -> 360;       // one and a half lines
            case 0x04 -> 480;       // double
            default -> 0;
        };
        int left = word(ruler + 4);
        int indent = word(ruler + 6);
        int right = word(ruler + 8);
        int tabCount = Math.min(10, word(ruler + 10));
        List<Tab> tabs = new ArrayList<>();
        for (int i = 0; i < tabCount; i++) {
            int location = word(ruler + 12 + 4 * i);
            int type = word(ruler + 14 + 4 * i);
            TabKind kind = switch (type) {
                case 0x0001 -> TabKind.RIGHT;
                case 0xffff -> TabKind.DECIMAL;
                default -> TabKind.LEFT;
            };
            tabs.add(new Tab(location * TWIPS_PER_UNIT, kind));
        }
        int rightIndent = Math.max(0, doc.textWidth() - right * TWIPS_PER_UNIT);
        return new Paragraph(alignment, left * TWIPS_PER_UNIT, (indent - left) * TWIPS_PER_UNIT,
                rightIndent, spacing, tabs, pageBreak, runs(blockStart, blockEnd, at));
    }

    private List<Run> runs(int blockStart, int blockEnd, int at) {
        List<Run> runs = new ArrayList<>();
        int font = word(at);
        int style = data[at + 2] & 0xff;
        int size = data[at + 3] & 0xff;
        int color = data[at + 4] & 0xff;
        StringBuilder text = new StringBuilder();
        int p = at + 7;
        boolean ended = false;
        while (p < blockEnd) {
            int ch = data[p++] & 0xff;
            if (ch == 0x0d) {
                ended = true;
                break;
            }
            if (ch >= 0x01 && ch <= 0x07) {
                flush(runs, text, font, style, size, color);
                int argument = (ch == 0x01) ? 2 : (ch <= 0x04 ? 1 : 0);
                if (p + argument > blockEnd) break;
                switch (ch) {
                    case 0x01 -> font = word(p);
                    case 0x02 -> style = data[p] & 0xff;
                    case 0x03 -> size = data[p] & 0xff;
                    case 0x04 -> color = data[p] & 0xff;
                    case 0x05 -> runs.add(run("", Field.PAGE, font, style, size, color));
                    case 0x06 -> runs.add(run("", Field.DATE, font, style, size, color));
                    case 0x07 -> runs.add(run("", Field.TIME, font, style, size, color));
                }
                p += argument;
            } else if (ch == 0x09) {
                text.append('\t');
            } else if (ch >= 0x20) {
                text.append(AppleCharacterSet.forIIGSChar(ch));
            }
        }
        flush(runs, text, font, style, size, color);
        if (!ended) doc.notes().add("A paragraph has no end mark.");
        return runs;
    }

    private void flush(List<Run> runs, StringBuilder text, int font, int style, int size, int color) {
        if (!text.isEmpty()) {
            runs.add(run(text.toString(), null, font, style, size, color));
            text.setLength(0);
        }
    }

    private Run run(String text, Field field, int font, int style, int size, int color) {
        int bits = style & 0x1f;
        if ((style & 0x40) != 0) bits |= RichText.SUPERSCRIPT;
        if ((style & 0x80) != 0) bits |= RichText.SUBSCRIPT;
        int rgb = palette[color & 0x0f];
        return new Run(text, field, RichText.fontName(font), size, bits, rgb);
    }

    private int word(int offset) {
        if (offset < 0 || offset + 2 > data.length) return 0;
        return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8;
    }

    private long dword(int offset) {
        return (word(offset) | (long) word(offset + 2) << 16);
    }
}
