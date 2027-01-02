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

import org.applecommander.converter.RichText.Paragraph;
import org.applecommander.converter.RichText.Run;
import org.applecommander.converter.RichText.Tab;

import java.util.ArrayList;
import java.util.List;

/// Writes a [RichText] document as RTF 1.x: a font table with the IIgs family names, a color
/// table, page size and margins, the running header and footer, and one `\par` per paragraph
/// with its alignment, indents, line spacing and tab stops. Each run is a group with its own
/// font, size, style and color. Characters outside ASCII are written as RTF Unicode escapes, so the output
/// is plain 7-bit text.
public final class RtfWriter {
    private final List<String> fonts = new ArrayList<>();
    private final List<Integer> colors = new ArrayList<>();

    private RtfWriter() {}

    /// Produce the RTF for a document.
    public static String write(RichText doc) {
        return new RtfWriter().toRtf(doc);
    }

    private String toRtf(RichText doc) {
        collect(doc.body());
        collect(doc.header());
        collect(doc.footer());
        if (fonts.isEmpty()) fonts.add(RichText.fontName(0xfffe));

        StringBuilder out = new StringBuilder();
        out.append("{\\rtf1\\ansi\\ansicpg1252\\uc1\\deff0\n");
        out.append("{\\fonttbl");
        for (int i = 0; i < fonts.size(); i++) {
            out.append("{\\f").append(i).append("\\fnil ");
            escape(out, fonts.get(i));
            out.append(";}");
        }
        out.append("}\n");
        out.append("{\\colortbl;");
        for (int rgb : colors) {
            out.append("\\red").append((rgb >> 16) & 0xff)
               .append("\\green").append((rgb >> 8) & 0xff)
               .append("\\blue").append(rgb & 0xff).append(';');
        }
        out.append("}\n");
        if (!doc.notes().isEmpty()) {
            out.append("{\\info{\\doccomm ");
            escape(out, String.join(" ", doc.notes()));
            out.append("}}\n");
        }
        out.append("\\paperw").append(doc.pageWidth())
           .append("\\paperh").append(doc.pageHeight())
           .append("\\margl").append(doc.leftMargin())
           .append("\\margr").append(doc.rightMargin())
           .append("\\deftab").append(doc.defaultTab());
        if (doc.firstPageNumber() != 1) {
            out.append("\\pgnstarts").append(doc.firstPageNumber()).append("\\pgnrestart");
        }
        out.append('\n');
        if (!doc.header().isEmpty()) {
            out.append("{\\header ");
            paragraphs(out, doc.header());
            out.append("}\n");
        }
        if (!doc.footer().isEmpty()) {
            out.append("{\\footer ");
            paragraphs(out, doc.footer());
            out.append("}\n");
        }
        paragraphs(out, doc.body());
        out.append("}\n");
        return out.toString();
    }

    private void collect(List<Paragraph> paragraphs) {
        for (Paragraph p : paragraphs) {
            for (Run r : p.runs()) {
                if (!fonts.contains(r.fontName())) fonts.add(r.fontName());
                if (r.color() >= 0 && !colors.contains(r.color())) colors.add(r.color());
            }
        }
    }

    private void paragraphs(StringBuilder out, List<Paragraph> paragraphs) {
        for (Paragraph p : paragraphs) {
            if (p.pageBreakBefore()) out.append("\\page\n");
            out.append("\\pard\\plain");
            out.append(switch (p.alignment()) {
                case LEFT -> "\\ql";
                case CENTER -> "\\qc";
                case RIGHT -> "\\qr";
                case JUSTIFY -> "\\qj";
            });
            if (p.leftIndent() != 0) out.append("\\li").append(p.leftIndent());
            if (p.firstLineIndent() != 0) out.append("\\fi").append(p.firstLineIndent());
            if (p.rightIndent() != 0) out.append("\\ri").append(p.rightIndent());
            if (p.lineSpacing() > 0) out.append("\\sl").append(p.lineSpacing()).append("\\slmult1");
            for (Tab tab : p.tabs()) {
                switch (tab.kind()) {
                    case RIGHT -> out.append("\\tqr");
                    case CENTER -> out.append("\\tqc");
                    case DECIMAL -> out.append("\\tqdec");
                    case LEFT -> { /* the default kind */ }
                }
                out.append("\\tx").append(tab.position());
            }
            out.append(' ');
            for (Run r : p.runs()) {
                run(out, r);
            }
            out.append("\\par\n");
        }
    }

    private void run(StringBuilder out, Run r) {
        out.append("{\\f").append(fonts.indexOf(r.fontName()));
        if (r.pointSize() > 0) out.append("\\fs").append(r.pointSize() * 2);
        if (r.color() >= 0) out.append("\\cf").append(colors.indexOf(r.color()) + 1);
        if (r.has(RichText.BOLD)) out.append("\\b");
        if (r.has(RichText.ITALIC)) out.append("\\i");
        if (r.has(RichText.UNDERLINE)) out.append("\\ul");
        if (r.has(RichText.OUTLINE)) out.append("\\outl");
        if (r.has(RichText.SHADOW)) out.append("\\shad");
        if (r.has(RichText.SUPERSCRIPT)) out.append("\\super");
        if (r.has(RichText.SUBSCRIPT)) out.append("\\sub");
        out.append(' ');
        if (r.field() != null) {
            String instruction = switch (r.field()) {
                case PAGE -> "PAGE";
                case DATE -> "DATE";
                case TIME -> "TIME";
            };
            out.append("{\\field{\\*\\fldinst ").append(instruction).append("}{\\fldrslt ");
            escape(out, r.field().placeholder);
            out.append("}}");
        } else {
            escape(out, r.text());
        }
        out.append('}');
    }

    /// Escape text for RTF: backslash and braces, tabs as `\tab`, other control characters
    /// dropped, and anything outside ASCII as a Unicode escape with a `?` fallback.
    static void escape(StringBuilder out, String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\\' || ch == '{' || ch == '}') {
                out.append('\\').append(ch);
            } else if (ch == '\t') {
                out.append("\\tab ");
            } else if (ch < 0x20 || ch == 0x7f) {
                // not text
            } else if (ch < 0x80) {
                out.append(ch);
            } else {
                out.append("\\u").append((int) (short) ch).append('?');
            }
        }
    }
}
