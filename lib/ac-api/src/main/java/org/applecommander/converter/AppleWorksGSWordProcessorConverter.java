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

import org.applecommander.filestore.FileEntry;
import org.applecommander.resource.FontFamily;
import org.applecommander.util.AppleCharacterSet;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;

public class AppleWorksGSWordProcessorConverter implements WordProcessorConverter {
    private final DataBuffer data;

    public AppleWorksGSWordProcessorConverter(FileEntry fileEntry) {
        this(fileEntry.getDataFork());
    }
    public AppleWorksGSWordProcessorConverter(DataBuffer data) {
        this.data = data;
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler handler) {
        data.position(0);
        data.readBuffer(282);   // Skip docHeader.
        final DataBuffer globals = data.readBuffer(386);
        final int startPage = globals.getUnsignedShort(52);
        handler.control(Control.SET_PAGE_NUMBER, startPage);
        // Each of the 3 sections are structured the same and handled identically.
        // We capture the body to allow the header and footer to be defined before the
        // document gets rendered.
        // The body is replayed even when a later chunk is damaged, so a file cut short
        // in its header or footer still gives its text; the error is then passed on.
        WordProcessorCapture captureHandler = new WordProcessorCapture();
        captureHandler.name("AppleWorks GS");
        try {
            processSection(captureHandler, DocumentSection.BODY);
            processSection(handler, DocumentSection.HEADER);
            processSection(handler, DocumentSection.FOOTER);
        } finally {
            captureHandler.replay(handler, false);
        }
    }

    public void processSection(EventHandler handler, DocumentSection section) {
        // Maintain current state in an effort to reduce the control messages.
        Control currentJustification = Control.ALIGN_LEFT;
        Control currentSpacing = Control.SPACING_SINGLE;

        handler.section(section);
        final int count = data.readUnsignedShort();
        // Save Arrays
        List<SaveArray> saveArrays = readSaveArrays(section, data, count);
        final int maxRulerNum = saveArrays.stream()
                .filter(sa -> sa.attributes() == 0)
                .mapToInt(SaveArray::rulerNum)
                .max().orElse(-1) + 1;
        // Rulers
        List<Ruler> rulers = readRulers(section, data, maxRulerNum);
        // Text Blocks
        int currentTextBlock = -1;
        DataBuffer textBlock = null;
        for (SaveArray sa : saveArrays) {
            if (textBlock == null || sa.textBlock() != currentTextBlock) {
                textBlock = readTextBlock(section, data);
                currentTextBlock = sa.textBlock();
            }
            if (sa.attributes() == 0) {
                Ruler ruler = rulers.get(sa.rulerNum());
                if (ruler.getJustification() != currentJustification) {
                    currentJustification = ruler.getJustification();
                    handler.control(currentJustification);
                }
                if (ruler.getSpacing() != currentSpacing) {
                    currentSpacing = ruler.getSpacing();
                    handler.control(currentSpacing);
                }
            }
            textBlock.position(sa.offset());
            processTextBlock(handler, textBlock);
            if (sa.attributes() == 1) {
                handler.control(Control.PAGE_BREAK);
            }
        }
    }

    /// Translate a Text Block into the appropriate event stream. The assumption is that
    /// `textBlock` has been positioned at the start.
    public void processTextBlock(EventHandler handler, DataBuffer textBlock) {
        DataBuffer header = textBlock.readBuffer(7);
        FontChange firstFont = new FontChange(header.readUnsignedShort());
        handler.font(firstFont.getFontFamily());
        StyleByte firstStyle = new StyleByte(header.readUnsignedByte());
        firstStyle.getStyles().forEach(handler::control);
        int firstSize = header.readUnsignedByte();
        if (firstSize != 0) {
            handler.control(Control.FONT_SIZE, firstSize);
        }
        StringBuilder sb = new StringBuilder();
        while (textBlock.peekUnsignedByte() != 0x0d) {
            int ch = textBlock.readUnsignedByte();
            if (ch >= 0x01 && ch <= 0x07) {
                if (!sb.isEmpty()) {
                    handler.text(sb.toString());
                    sb.setLength(0);
                }
                switch (ch) {
                    // Font change
                    case 0x01 -> {
                        FontChange fontChange = new FontChange(textBlock.readUnsignedShort());
                        handler.font(fontChange.getFontFamily());
                    }
                    // Style change
                    case 0x02 -> {
                        StyleByte style = new StyleByte(textBlock.readUnsignedByte());
                        style.getStyles().forEach(handler::control);
                    }
                    // Size change
                    case 0x03 -> {
                        int fontSize = textBlock.readUnsignedByte();
                        if (fontSize != 0) handler.control(Control.FONT_SIZE, fontSize);
                    }
                    // Color change (ignored)
                    case 0x04 -> textBlock.readUnsignedByte();
                    // Page token
                    case 0x05 -> handler.control(Control.SHOW_PAGE_NUMBER);
                    // Date token
                    case 0x06 -> handler.control(Control.PRINT_DATE);
                    // Time token
                    case 0x07 -> handler.control(Control.PRINT_TIME);
                }
            }
            else if (ch == 0x09) {
                sb.append("\t");
            }
            else {
                sb.append(AppleCharacterSet.forIIGSChar(ch));
            }
        }
        textBlock.readUnsignedByte();   // consume the $0D
        sb.append("\n");
        handler.text(sb.toString());
    }

    public List<SaveArray> readSaveArrays(DocumentSection section, DataBuffer data, final int count) {
        List<SaveArray> saveArrays = new ArrayList<>();
        while (saveArrays.size() < count) {
            DataBuffer saData = data.readBuffer(12);
            int textBlock = saData.readUnsignedShort();
            int offset = saData.readUnsignedShort();
            int attributes = saData.readUnsignedShort();
            int rulerNum = saData.readUnsignedShort();
            saData.readUnsignedShort();
            int numLines = saData.readUnsignedShort();
            saveArrays.add(new SaveArray(textBlock, offset, attributes, rulerNum, numLines));
        }
        return saveArrays;
    }

    public List<Ruler> readRulers(DocumentSection section, DataBuffer data, final int maxRulerNum) {
        List<Ruler> rulers = new ArrayList<>();
        while (rulers.size() < maxRulerNum) {
            DataBuffer rulerData = data.readBuffer(52);
            int numParagraphs = rulerData.readUnsignedShort();
            int statusBits = rulerData.readUnsignedShort();
            int leftMargin = rulerData.readUnsignedShort();
            int indentMargin = rulerData.readUnsignedShort();
            int rightMargin = rulerData.readUnsignedShort();
            int numTabs = rulerData.readUnsignedShort();
            rulers.add(new Ruler(numParagraphs, statusBits));
        }
        return rulers;
    }

    public DataBuffer readTextBlock(DocumentSection section, DataBuffer data) {
        // Text Block Record is redundant per documentation! But we've found a use for it.
        int textBlockRecord = data.readInt();
        return data.readBuffer(textBlockRecord);
    }

    public record SaveArray(int textBlock, int offset, int attributes, int rulerNum, int numLines) {}
    public record Ruler(int numParagraphs, int statusBits) {
        public Control getJustification() {
            return switch (statusBits & 0xf0) {
                case 0x80 -> Control.ALIGN_JUSTIFY;
                case 0x40 -> Control.ALIGN_RIGHT;
                case 0x20 -> Control.ALIGN_CENTER;
                default -> Control.ALIGN_LEFT;
            };
        }
        public Control getSpacing() {
            return switch (statusBits & 0x07) {
                case 0x04 -> Control.SPACING_TRIPLE;
                case 0x02 -> Control.SPACING_DOUBLE;
                default -> Control.SPACING_SINGLE;
            };
        }
    }
    public record FontChange(int fontFamilyID) {
        public FontFamily getFontFamily() {
            for (FontFamily fontFamily : FontFamily.values()) {
                if (fontFamily.id == fontFamilyID) {
                    return fontFamily;
                }
            }
            return FontFamily.DEFAULT_MONOSPACE;
        }
    }
    public record StyleByte(int styleByte) {
        public List<Control> getStyles() {
            List<Control> styles = new ArrayList<>();
            styles.add(toggle(0x80, Control.BEGIN_SUBSCRIPT, Control.END_SUBSCRIPT));
            styles.add(toggle(0x40, Control.BEGIN_SUPERSCRIPT, Control.END_SUPERSCRIPT));
            styles.add(toggle(0x04, Control.BEGIN_UNDERLINE, Control.END_UNDERLINE));
            styles.add(toggle(0x02, Control.BEGIN_ITALIC, Control.END_ITALIC));
            styles.add(toggle(0x01, Control.BEGIN_BOLD, Control.END_BOLD));
            return styles;
        }
        private Control toggle(int flag, Control on, Control off) {
            return (styleByte & flag) != 0 ? on : off;
        }
    }
}
