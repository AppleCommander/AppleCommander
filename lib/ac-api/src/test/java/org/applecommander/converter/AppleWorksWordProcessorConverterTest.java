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
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppleWorksWordProcessorConverterTest {
    @Test
    public void tabsAndStickySpacesSurvive() {
        // AppleWorks 3.0 document (SFMinVers 30, so the first line record is skipped) with
        // one paragraph: "Name", tab ($16) and two tab fill bytes ($17), "Bird", then a
        // second paragraph with a sticky space ($0B).
        byte[] header = new byte[300];
        header[4] = 0x4f;
        header[183] = 30;
        DataBuffer data = DataBuffer.wrap(concat(header,
                bytes(0x00, 0x00),
                bytes(13, 0x00, 0x00, 0x80 | 11), "Name".getBytes(), bytes(0x16, 0x17, 0x17), "Bird".getBytes(),
                bytes(10, 0x00, 0x00, 0x80 | 8), "New".getBytes(), bytes(0x0b), "York".getBytes(),
                bytes(0xff, 0xff)));
        TextCapture capture = new TextCapture();
        new AppleWorksWordProcessorConverter(data).convert(capture);
        assertEquals("AppleWorks WP v3.0", capture.name);
        assertEquals("Name\tBird\nNew[NBSP]York\n", capture.text.toString());
    }

    static byte[] bytes(int... values) {
        byte[] b = new byte[values.length];
        for (int i=0; i<values.length; i++) b[i] = (byte) values[i];
        return b;
    }

    static byte[] concat(byte[]... parts) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (byte[] part : parts) out.writeBytes(part);
        return out.toByteArray();
    }

    static class TextCapture implements WordProcessorConverter.EventHandler {
        String name;
        final StringBuilder text = new StringBuilder();
        @Override
        public void name(String name) { this.name = name; }
        @Override
        public void text(String text) { this.text.append(text); }
        @Override
        public void control(WordProcessorConverter.Control control, int... args) {
            if (control == WordProcessorConverter.Control.NONBREAKING_SPACE) text.append("[NBSP]");
        }
        @Override
        public void section(WordProcessorConverter.DocumentSection documentSection) {}
        @Override
        public void font(FontFamily fontFamily) {}
    }
}
