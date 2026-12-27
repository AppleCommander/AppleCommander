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
import org.openpdf.text.*;
import org.openpdf.text.pdf.PdfWriter;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WordProcessorPDFGenerator implements EventHandler {
    private final ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
    private final Document document = new Document();
    private final PdfWriter pdfWriter = PdfWriter.getInstance(document, outputStream);
    private final int fontAdjustment;
    private final Map<String, Font> fontsInUse = new HashMap<>();
    private Paragraph currentParagraph;
    private final List<Phrase> phrases = new ArrayList<>();
    private DocumentSection currentSection = DocumentSection.BODY;
    private FontFamily currentFontFamily = FontFamily.DEFAULT_MONOSPACE;
    private int fontSize = 12;
    private boolean isBold = false;
    private boolean isItalic = false;
    private boolean isUnderline = false;
    private boolean isSuperscript = false;
    private boolean isSubscript = false;

    public WordProcessorPDFGenerator(String title, int fontAdjustment) {
        this.fontAdjustment = fontAdjustment;
        document.addTitle(title);
        currentParagraph = new Paragraph();
    }

    public byte[] getPDF() {
        if (!currentParagraph.isEmpty()) {
            document.add(currentParagraph);
        }
        // be certain any header/footer activity is also completed
        section(DocumentSection.BODY);
        document.close();
        return outputStream.toByteArray();
    }

    /// Indicates the name (and version, if applicable) of the source application.
    @Override
    public void name(String name) {
        document.addProducer(name);
    }

    /// Add a text string into the resulting document.
    @Override
    public void text(String text) {
        if (currentSection == DocumentSection.BODY) {
            if (!document.isOpen()) {
                document.open();
            }
            renderBody(text);
        }
        else {
            renderHeadFooter(text);
        }
    }

    /// Render the text string into the PDF body.
    public void renderBody(String text) {
        Chunk chunk = createChunk();
        boolean beforeChars = true;
        for (char ch : text.toCharArray()) {
            if (ch == '\n') {
                chunk.append("\n");
                if (!chunk.isEmpty()) {
                    currentParagraph.add(chunk);
                    nextParagraph();
                    chunk = createChunk();
                }
            }
            else if (ch == ' ' && beforeChars) {
                // automatically make this a non-breaking space so it doesn't get eaten up
                chunk.append("\u00a0");
            }
            else {
                chunk.append(Character.toString(ch));
                beforeChars = false;
            }
        }
        if (!chunk.isEmpty()) {
            currentParagraph.add(chunk);
        }
    }

    /// Render the text string into the PDF header or footer.
    /// The logic and target is a bit different.
    public void renderHeadFooter(String text) {
        if (phrases.isEmpty()) {
            phrases.add(new Phrase());
        }
        Phrase phrase = phrases.getLast();
        Chunk chunk = createChunk();
        boolean beforeChars = true;
        for (char ch : text.toCharArray()) {
            if (ch == '\n') {
                chunk.append("\n");
                if (!chunk.isEmpty()) {
                    phrase.add(chunk);
                    chunk = createChunk();
                }
            }
            else if (ch == ' ' && beforeChars) {
                // automatically make this a non-breaking space so it doesn't get eaten up
                chunk.append("\u00a0");
            }
            else {
                chunk.append(Character.toString(ch));
                beforeChars = false;
            }
        }
        if (!chunk.isEmpty()) {
            phrase.add(chunk);
        }
    }

    private Chunk createChunk() {
        Font font = getFont();
        Chunk chunk = new Chunk();
        chunk.setFont(font);
        if (isSuperscript) {
            chunk.setTextRise(4.0f);
        }
        if (isSubscript) {
            chunk.setTextRise(-4.0f);
        }
        return chunk;
    }

    private void nextParagraph() {
        int priorAlignment = currentParagraph.getAlignment();
        document.add(currentParagraph);
        currentParagraph = new Paragraph();
        currentParagraph.setAlignment(priorAlignment);
    }

    private Font getFont() {
        StringBuilder sb = new StringBuilder(currentFontFamily.text);
        if (isBold) sb.append(",bold");
        if (isItalic) sb.append(",italic");
        if (isUnderline) sb.append(",underline");
        if (isSuperscript) sb.append(",superscript");
        if (isSubscript) sb.append(",subscript");
        return fontsInUse.computeIfAbsent(sb.toString(), _ -> {
            int family = switch (currentFontFamily) {
                case SYMBOL -> Font.SYMBOL;
                case ZAPF_DINGBATS -> Font.ZAPFDINGBATS;
                case COURIER, DEFAULT_MONOSPACE -> Font.COURIER;
                case HELVETICA, HELVETICA_NARROW -> Font.HELVETICA;
                default -> Font.TIMES_ROMAN;
            };
            int style = 0;
            if (isBold) style |= Font.BOLD;
            if (isItalic) style |= Font.ITALIC;
            if (isUnderline) style |= Font.UNDERLINE;
            return new Font(family, fontSize, style);
        });
    }

    /// Handler a control element. Note that some elements _can_ have parameters, but
    /// they can vary across formats, so supply sensible defaults and code for the no-args
    /// situations.
    @Override
    public void control(Control control, int... args) {
        int arg0 = args.length > 0 ? args[0] : 0;
        switch (control) {
            case BEGIN_BOLD -> isBold = true;
            case END_BOLD -> isBold = false;
            case BEGIN_ITALIC -> isItalic = true;
            case END_ITALIC -> isItalic = false;
            case BEGIN_UNDERLINE -> isUnderline = true;
            case END_UNDERLINE -> isUnderline = false;
            case BEGIN_SUPERSCRIPT -> isSuperscript = true;
            case END_SUPERSCRIPT -> isSuperscript = false;
            case BEGIN_SUBSCRIPT -> isSubscript = true;
            case END_SUBSCRIPT -> isSubscript = false;
            case FONT_SIZE -> fontSize = arg0 + fontAdjustment;
            case INDENT_CHARS -> text(Strings.repeat("\u00a0", arg0));
            case NONBREAKING_SPACE -> text("\u00a0");
            case ALIGN_LEFT -> currentParagraph.setAlignment(Element.ALIGN_LEFT);
            case ALIGN_RIGHT -> currentParagraph.setAlignment(Element.ALIGN_RIGHT);
            case ALIGN_CENTER -> currentParagraph.setAlignment(Element.ALIGN_CENTER);
            case ALIGN_JUSTIFY -> currentParagraph.setAlignment(Element.ALIGN_JUSTIFIED);
            case SET_PAGE_NUMBER -> document.setPageCount(arg0);
            case PAGE_BREAK -> {
                if (!currentParagraph.isEmpty()) {
                    nextParagraph();
                }
                document.newPage();
            }
            case PRINT_DATE -> text("[date]");
            case PRINT_TIME -> text("[time]");
            case SHOW_PAGE_NUMBER -> {
                if (currentSection == DocumentSection.BODY) {
                    text(Integer.toString(pdfWriter.getPageNumber()));
                }
                else {
                    // The HeaderFooter handles the page number, but we need two Phrase objects
                    while (phrases.size() < 2) {
                        phrases.add(new Phrase());
                    }
                }
            }
        }
    }

    /// Identifies which section of the document is being processed.
    @Override
    public void section(DocumentSection documentSection) {
        if (currentSection == DocumentSection.HEADER) {
            document.setHeader(createHeaderFooter());
        }
        else if (currentSection == DocumentSection.FOOTER) {
            document.setFooter(createHeaderFooter());
        }
        this.currentSection = documentSection;
    }
    private HeaderFooter createHeaderFooter() {
        HeaderFooter headerFooter = switch (phrases.size()) {
            case 1 -> new HeaderFooter(phrases.getFirst(), false);
            case 2 -> new HeaderFooter(phrases.get(0), phrases.get(1));
            default -> new HeaderFooter(false);
        };
        headerFooter.setBorder(Rectangle.NO_BORDER);
        phrases.clear();
        return headerFooter;
    }

    /// Indicate what type of font to use. It is likely that the font does not exist
    /// on the system, so leaving that to implementation to "figure it out."
    @Override
    public void font(FontFamily fontFamily) {
        this.currentFontFamily = fontFamily;
    }
}
