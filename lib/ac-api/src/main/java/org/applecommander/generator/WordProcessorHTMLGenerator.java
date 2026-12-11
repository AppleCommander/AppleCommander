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
package org.applecommander.generator;

import com.google.common.base.Strings;
import org.applecommander.converter.WordProcessorConverter.Control;
import org.applecommander.converter.WordProcessorConverter.DocumentSection;
import org.applecommander.converter.WordProcessorConverter.EventHandler;
import org.applecommander.resource.FontFamily;

import java.io.PrintWriter;
import java.io.StringWriter;

/// Convert a word processor set of events into HTML.
/// Note that spans are used for alignment and font details. Lots and lots of spans.
public class WordProcessorHTMLGenerator implements EventHandler {
    private final StringWriter sw = new StringWriter();
    private final PrintWriter pw = new PrintWriter(sw);
    private final StyleTracker styleTracker;
    private DocumentSection currentSection = DocumentSection.BODY;
    private boolean inDiv;
    private boolean inSpan;

    public WordProcessorHTMLGenerator(int fontAdjustment) {
        this.styleTracker = new StyleTracker(fontAdjustment);
        reset();
    }

    public String get() {
        endDiv();
        pw.printf("""
                </body>
                </html>""");
        pw.flush();
        // Done!
        return sw.toString();
    }
    public void reset() {
        inDiv = false;
        inSpan = false;
        sw.getBuffer().setLength(0);
        pw.printf("""
                <!DOCTYPE html>
                <html>
                <body>
                """);
    }

    public void beginDiv() {
        endDiv();
        pw.printf("<div style='%s'>\n", styleTracker.getDivStyle());
        inDiv = true;
    }

    public void endDiv() {
        if (inSpan) {
            endSpan();
        }
        if (inDiv) {
            pw.printf("  <br/>\n");
            pw.printf("</div>\n");
            inDiv = false;
        }
    }

    public void beginSpan() {
        if (!inSpan) {
            if (!inDiv) beginDiv();
            pw.printf("  <span style='%s'>", styleTracker.getSpanStyle());
            inSpan = true;
        }
    }

    public void endSpan() {
        if (inSpan) {
            pw.printf("</span>\n");
            inSpan = false;
        }
    }

    /// Indicates the name (and version, if applicable) of the source application.
    @Override
    public void name(String name) {
        // Do Nothing
    }

    /// Add a text string into the resulting document.
    @Override
    public void text(String text) {
        if (currentSection != DocumentSection.BODY) {
            return;
        }
        for (char ch : text.toCharArray()) {
            beginSpan();
            switch (ch) {
                case '\n' -> endDiv();
                case '<' -> pw.print("&lt;");
                case '>' -> pw.print("&gt;");
                case '&' -> pw.print("&amp;");
                default -> pw.print(ch);
            }
        }
        endSpan();
    }

    /// Handler a control element. Note that some elements _can_ have parameters, but
    /// they can vary across formats, so supply sensible defaults and code for the no-args
    /// situations.
    @Override
    public void control(Control control, int... args) {
        if (currentSection != DocumentSection.BODY) {
            return;
        }
        int arg0 = args.length > 0 ? args[0] : 0;
        switch (control) {
            case BEGIN_BOLD -> styleTracker.setBold(true);
            case END_BOLD -> styleTracker.setBold(false);
            case BEGIN_SUPERSCRIPT -> styleTracker.setSuperscript(true);
            case END_SUPERSCRIPT -> styleTracker.setSuperscript(false);
            case BEGIN_SUBSCRIPT -> styleTracker.setSubscript(true);
            case END_SUBSCRIPT -> styleTracker.setSubscript(false);
            case BEGIN_UNDERLINE -> styleTracker.setUnderline(true);
            case END_UNDERLINE -> styleTracker.setUnderline(false);
            case SHOW_PAGE_NUMBER -> pw.print("[page#]");
            case PRINT_DATE -> pw.print("[date]");
            case PRINT_TIME -> pw.print("[time]");
            case INDENT_CHARS -> pw.print(Strings.repeat("&nbsp;", arg0));
            case ALIGN_JUSTIFY, ALIGN_LEFT, ALIGN_RIGHT, ALIGN_CENTER -> styleTracker.setAlignment(control);
            case BEGIN_ITALIC -> styleTracker.setItalic(true);
            case END_ITALIC -> styleTracker.setItalic(false);
            case FONT_SIZE -> styleTracker.setFontSize(arg0);
            case NONBREAKING_SPACE -> pw.print("&nbsp;");
        }
    }

    /// Identifies which section of the document is being processed.
    @Override
    public void section(DocumentSection documentSection) {
        this.currentSection = documentSection;
    }

    /// Indicate what type of font to use. It is likely that the font does not exist
    /// on the system, so leaving that to implementation to "figure it out."
    @Override
    public void font(FontFamily fontFamily) {
        if (currentSection != DocumentSection.BODY) {
            return;
        }
        styleTracker.setFontFamily(fontFamily);
    }

    /// This component tracks styles.
    public static class StyleTracker {
        private int fontSize;
        private final int fontAdjustment;
        private FontFamily fontFamily = FontFamily.DEFAULT_MONOSPACE;
        private boolean bold = false;
        private boolean underline = false;
        private boolean italic = false;
        private boolean superscript = false;
        private boolean subscript = false;
        private Control alignment = Control.ALIGN_LEFT;

        public StyleTracker(int fontAdjustment) {
            this.fontSize = 12;
            this.fontAdjustment = fontAdjustment;
        }

        public void setAlignment(Control alignment) {
            this.alignment = alignment;
        }
        public void setBold(boolean bold) {
            this.bold = bold;
        }
        public void setFontSize(int fontSize) {
            this.fontSize = fontSize + fontAdjustment;
        }
        public void setFontFamily(FontFamily fontFamily) {
            this.fontFamily = fontFamily;
        }
        public void setItalic(boolean italic) {
            this.italic = italic;
        }
        public void setUnderline(boolean underline) {
            this.underline = underline;
        }
        public void setSuperscript(boolean superscript) {
            this.superscript = superscript;
        }
        public void setSubscript(boolean subscript) {
            this.subscript = subscript;
        }

        public String getSpanStyle() {
            StringBuilder sb = new StringBuilder();
            sb.append("font: ");
            if (italic) {
                sb.append("italic ");
            }
            if (bold) {
                sb.append("bold ");
            }
            sb.append(fontSize);
            sb.append("pt ");
            sb.append(fontFamily.fixedWidth ? "monospace; " : "system-ui; ");
            if (superscript) {
                sb.append("font-variant-position: super; ");
            }
            if (subscript) {
                sb.append("font-variant-position: sub; ");
            }
            if (underline) {
                sb.append("text-decoration: underline; ");
            }
            return sb.toString();
        }
        public String getDivStyle() {
            StringBuilder sb = new StringBuilder();
            sb.append("text-align: ");
            sb.append(switch (alignment) {
                case ALIGN_CENTER -> "center";
                case ALIGN_JUSTIFY -> "justify";
                case ALIGN_RIGHT -> "right";
                default -> "left";
            });
            sb.append(";");
            return sb.toString();
        }
    }
}
