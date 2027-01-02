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

import org.applecommander.resource.FontFamily;

import java.util.ArrayList;
import java.util.List;

/// A small formatted-text model for Apple IIgs word processor documents: paragraphs with
/// their ruler settings, made of runs of text in one font, size, style and color. Readers
/// fill it from a file; [RtfWriter] writes it out. Measurements are in twips (1/1440 inch),
/// as RTF uses them.
public final class RichText {
    /// Style bits. The first five are the QuickDraw II text face bits as AppleWorks GS and
    /// TextEdit store them; superscript and subscript are this model's own.
    public static final int BOLD = 0x01;
    public static final int ITALIC = 0x02;
    public static final int UNDERLINE = 0x04;
    public static final int OUTLINE = 0x08;
    public static final int SHADOW = 0x10;
    public static final int SUPERSCRIPT = 0x100;
    public static final int SUBSCRIPT = 0x200;

    /// Twips in one inch.
    public static final int TWIPS_PER_INCH = 1440;

    private final List<Paragraph> body = new ArrayList<>();
    private final List<Paragraph> header = new ArrayList<>();
    private final List<Paragraph> footer = new ArrayList<>();
    private int pageWidth = 12240;      // US Letter
    private int pageHeight = 15840;
    private int leftMargin = 1440;
    private int rightMargin = 1440;
    private int defaultTab = 720;
    private int firstPageNumber = 1;
    private final List<String> notes = new ArrayList<>();

    public List<Paragraph> body() { return body; }
    public List<Paragraph> header() { return header; }
    public List<Paragraph> footer() { return footer; }
    public int pageWidth() { return pageWidth; }
    public int pageHeight() { return pageHeight; }
    public int leftMargin() { return leftMargin; }
    public int rightMargin() { return rightMargin; }
    public int defaultTab() { return defaultTab; }
    public int firstPageNumber() { return firstPageNumber; }
    /// Problems met while reading (for example a damaged structure); the text read before
    /// the problem is kept.
    public List<String> notes() { return notes; }

    public void setPage(int width, int height, int left, int right) {
        this.pageWidth = width;
        this.pageHeight = height;
        this.leftMargin = left;
        this.rightMargin = right;
    }
    public void setDefaultTab(int defaultTab) { this.defaultTab = defaultTab; }
    public void setFirstPageNumber(int firstPageNumber) { this.firstPageNumber = firstPageNumber; }

    /// The width between the page margins, in twips.
    public int textWidth() {
        return pageWidth - leftMargin - rightMargin;
    }

    /// The plain text of the body, one line per paragraph, with placeholders shown as
    /// `[Page#]`, `[Date]` and `[Time]`.
    public String bodyText() {
        StringBuilder sb = new StringBuilder();
        for (Paragraph p : body) {
            for (Run r : p.runs()) {
                sb.append(r.field() == null ? r.text() : r.field().placeholder);
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    public enum Alignment { LEFT, CENTER, RIGHT, JUSTIFY }

    public enum TabKind { LEFT, RIGHT, CENTER, DECIMAL }

    /// A field the word processor fills in when it prints.
    public enum Field {
        PAGE("[Page#]"), DATE("[Date]"), TIME("[Time]");

        public final String placeholder;
        Field(String placeholder) { this.placeholder = placeholder; }
    }

    /// A tab stop, measured from the left page margin.
    public record Tab(int position, TabKind kind) {}

    /// A run of text in one face. `color` is `0xRRGGBB`, or -1 for the default (black).
    /// A run with a `field` stands for that field and has no text of its own.
    public record Run(String text, Field field, String fontName, int pointSize, int style, int color) {
        public boolean has(int styleBit) {
            return (style & styleBit) != 0;
        }
    }

    /// A paragraph with its ruler: indents from the page margins (the first line relative to
    /// the left indent, as RTF has it), line spacing in twips (0 for single), tab stops, and
    /// whether a page break comes before it.
    public record Paragraph(Alignment alignment, int leftIndent, int firstLineIndent, int rightIndent,
                            int lineSpacing, List<Tab> tabs, boolean pageBreakBefore, List<Run> runs) {}

    /// Look up a IIgs font family name by family number; unknown numbers are named "Font n".
    public static String fontName(int familyNumber) {
        for (FontFamily family : FontFamily.values()) {
            if (family.id == familyNumber && family != FontFamily.DEFAULT_MONOSPACE
                    && family != FontFamily.DEFAULT_PROPORTIONAL) {
                return family.text;
            }
        }
        if (familyNumber == 0) return "System";
        return "Font " + familyNumber;
    }

    /// Convert a QuickDraw II color table entry (`$0RGB`, four bits each) to `0xRRGGBB`.
    public static int rgbOf(int colorWord) {
        int r = (colorWord >> 8) & 0xf;
        int g = (colorWord >> 4) & 0xf;
        int b = colorWord & 0xf;
        return (r * 17) << 16 | (g * 17) << 8 | (b * 17);
    }
}
