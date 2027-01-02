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
import org.applecommander.converter.RichText.Paragraph;
import org.applecommander.converter.RichText.Run;
import org.applecommander.converter.RichText.Tab;
import org.applecommander.converter.RichText.TabKind;
import org.applecommander.resource.ResourceFork;
import org.applecommander.resource.StyleItem;
import org.applecommander.resource.TEFormat;
import org.applecommander.resource.TERuler;
import org.applecommander.resource.TEStyle;
import org.applecommander.resource.TabItem;
import org.applecommander.util.AppleCharacterSet;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;

/// Reads an Apple IIgs Teach document (file type $50, auxiliary type $5445) into [RichText].
///
/// The data fork is the text (Mac OS Roman, a carriage return ends each paragraph). The
/// resource fork holds an rStyleBlock ($8012, ID 1): a TextEdit `TEFormat` with the ruler,
/// the style list and the style runs, which upstream's [TEFormat] reads. Teach keeps one
/// ruler for the whole document. Each style is a `FontID` (family word, face byte, size
/// byte), a foreground and a background color word. TextEdit draws in 640 mode with a 4-bit
/// color repeated in all four nibbles of the color word; this reader shows the low nibble as
/// the standard 640-mode palette color. Ruler positions are 640-mode pixels; this reader
/// takes them as 80 per inch, as AppleWorks GS rulers are, and uses the same page as
/// [AppleWorksGSRichTextReader].
///
/// The format is from Apple II File Type Note $50/$5445 (Teach Document) and the Apple IIGS
/// Toolbox Reference, volume 3, TextEdit Tool Set. That Teach keeps one ruler per document
/// and defaults to Shaston 8 was observed in files Teach saved.
///
/// A missing or damaged resource fork does not throw: the text is shown in Shaston 8 and the
/// problem is added to [RichText#notes()].
public final class TeachRichTextReader {
    /// The 640-mode standard palette.
    private static final int[] PALETTE_640 = {
            0x000, 0x00f, 0xff0, 0xfff, 0x000, 0xd00, 0x0e0, 0xfff,
            0x000, 0x00f, 0xff0, 0xfff, 0x000, 0xd00, 0x0e0, 0xfff,
    };
    private static final int SHASTON = 0xfffe;
    private static final int TWIPS_PER_PIXEL = AppleWorksGSRichTextReader.TWIPS_PER_UNIT;

    private TeachRichTextReader() {}

    /// Read a document from its data fork and its resource fork (null or empty when there is none).
    public static RichText read(byte[] dataFork, byte[] resourceFork) {
        RichText doc = new RichText();
        int margin = AppleWorksGSRichTextReader.PAGE_MARGIN;
        doc.setPage(12240, 15840, margin, margin);

        TEFormat format = null;
        if (resourceFork == null || resourceFork.length == 0) {
            doc.notes().add("There is no resource fork; the text is shown in Shaston 8.");
        } else {
            try {
                format = ResourceFork.read(DataBuffer.wrap(resourceFork))
                        .find(0x8012, 1, TEFormat::new).orElse(null);
                if (format == null) {
                    doc.notes().add("The resource fork has no style block; the text is shown in Shaston 8.");
                }
            } catch (RuntimeException ex) {
                doc.notes().add("The resource fork could not be read; the text is shown in Shaston 8.");
            }
        }

        // Paragraph settings from the document's ruler.
        Alignment alignment = Alignment.LEFT;
        int left = 0, indent = 0, right = 0;
        List<Tab> tabs = new ArrayList<>();
        if (format != null && !format.theRulerList().isEmpty()) {
            TERuler ruler = format.theRulerList().getFirst();
            alignment = switch (ruler.just()) {
                case 0xffff -> Alignment.RIGHT;
                case 1 -> Alignment.CENTER;
                case 2 -> Alignment.JUSTIFY;
                default -> Alignment.LEFT;
            };
            left = (short) ruler.leftMargin() * TWIPS_PER_PIXEL;
            indent = (short) ruler.leftIndent() * TWIPS_PER_PIXEL;
            int rightMargin = (short) ruler.rightMargin() * TWIPS_PER_PIXEL;
            if (rightMargin > 0) right = Math.max(0, doc.textWidth() - rightMargin);
            if (ruler.regularTab() > 0) doc.setDefaultTab(ruler.regularTab() * TWIPS_PER_PIXEL);
            for (TabItem tab : ruler.theTabs()) {
                tabs.add(new Tab(tab.tabData() * TWIPS_PER_PIXEL, TabKind.LEFT));
            }
        }

        // Style runs over the text.
        List<int[]> spans = new ArrayList<>();      // {length, style index}
        List<TEStyle> styles = format == null ? List.of() : format.theStyleList();
        if (format != null) {
            long covered = 0;
            for (StyleItem item : format.theStyles()) {
                if (item.isUnused() || item.length() <= 0) continue;
                spans.add(new int[] { item.length(), item.offset() / TEStyle.SIZE });
                covered += item.length();
            }
            if (covered != dataFork.length) {
                doc.notes().add(String.format("The style runs cover %d characters; the text has %d.",
                        covered, dataFork.length));
            }
        }

        List<Run> runs = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int span = 0;
        int remaining = spans.isEmpty() ? Integer.MAX_VALUE : spans.getFirst()[0];
        Run face = face(styles, spans.isEmpty() ? -1 : spans.getFirst()[1]);
        for (byte b : dataFork) {
            while (remaining == 0) {
                flush(runs, text, face);
                span++;
                if (span < spans.size()) {
                    remaining = spans.get(span)[0];
                    face = face(styles, spans.get(span)[1]);
                } else {
                    remaining = Integer.MAX_VALUE;     // the last style goes on
                }
            }
            remaining--;
            int ch = b & 0xff;
            if (ch == 0x0d) {
                flush(runs, text, face);
                doc.body().add(new Paragraph(alignment, left, indent - left, right, 0, tabs, false, runs));
                runs = new ArrayList<>();
            } else if (ch == 0x09) {
                text.append('\t');
            } else if (ch >= 0x20) {
                text.append(AppleCharacterSet.forIIGSChar(ch));
            }
        }
        flush(runs, text, face);
        if (!runs.isEmpty()) {
            doc.body().add(new Paragraph(alignment, left, indent - left, right, 0, tabs, false, runs));
        }
        return doc;
    }

    /// A run with no text that carries the face of a style (or Shaston 8 when there is none).
    private static Run face(List<TEStyle> styles, int index) {
        if (index < 0 || index >= styles.size()) {
            return new Run("", null, RichText.fontName(SHASTON), 8, 0, -1);
        }
        TEStyle style = styles.get(index);
        int bits = style.fontID().getStyle() & 0x1f;
        int rgb = RichText.rgbOf(PALETTE_640[style.foreColor() & 0x0f]);
        return new Run("", null, RichText.fontName(style.fontID().getFamilyNumber()),
                style.fontID().getSize(), bits, rgb);
    }

    private static void flush(List<Run> runs, StringBuilder text, Run face) {
        if (!text.isEmpty()) {
            runs.add(new Run(text.toString(), null, face.fontName(), face.pointSize(), face.style(), face.color()));
            text.setLength(0);
        }
    }
}
