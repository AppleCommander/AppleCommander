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
package org.applecommander.resource;

import org.applecommander.util.DataBuffer;
import org.applecommander.util.HexDumpUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ResourceTest {
    private static final String RESOURCE_FORK_WITH_TEFORMAT_DATA = """
            .hexdump
            00000000  00 00 00 00 8c 00 00 00  3e 01 00 00 00 00 00 00  |........>.......|
            00000010  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
            *
            00000080  00 00 00 00 00 00 00 00  00 00 00 00 e4 80 e0 00  |................|
            00000090  03 00 8c 00 00 00 3e 01  00 00 74 00 03 00 fe 0f  |......>...t.....|
            000000a0  0a 00 00 00 02 00 00 00  0a 00 01 00 9a 04 00 00  |................|
            000000b0  65 fb ff ff 00 00 00 00  00 00 00 00 00 00 00 00  |e...............|
            000000c0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
            *
            00000100  01 70 01 00 00 00 90 04  00 00 00 00 0a 00 00 00  |.p..............|
            00000110  e8 8b e0 00 12 80 01 00  00 00 ca 01 00 00 00 00  |................|
            00000120  c6 02 00 00 24 8c e0 00  00 00 00 00 00 00 00 00  |....$...........|
            00000130  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
            *
            000001c0  00 00 00 00 00 00 00 00  00 00 00 00 14 00 00 00  |................|
            000001d0  00 00 00 00 5d 02 00 00  00 00 00 00 00 00 00 00  |....]...........|
            000001e0  01 00 40 00 6c 00 00 00  fe ff 00 08 00 00 ff ff  |..@.l...........|
            000001f0  00 00 00 00 14 00 00 0c  00 00 ff ff 00 00 00 00  |................|
            00000200  fe ff 01 08 00 00 ff ff  00 00 00 00 fe ff 02 08  |................|
            00000210  00 00 ff ff 00 00 00 00  16 00 00 0c 00 00 ff ff  |................|
            00000220  00 00 00 00 fe ff 00 0c  00 00 ff ff 00 00 00 00  |................|
            00000230  fe ff 03 08 00 00 ff ff  00 00 00 00 fe ff 05 08  |................|
            00000240  00 00 ff ff 00 00 00 00  16 00 00 08 00 00 ff ff  |................|
            00000250  00 00 00 00 47 00 00 00  4d 00 00 00 00 00 00 00  |....G...M.......|
            00000260  07 00 00 00 18 00 00 00  37 01 00 00 00 00 00 00  |........7.......|
            00000270  09 00 00 00 18 00 00 00  96 00 00 00 00 00 00 00  |................|
            00000280  05 00 00 00 24 00 00 00  41 00 00 00 00 00 00 00  |....$...A.......|
            00000290  06 00 00 00 18 00 00 00  08 00 00 00 00 00 00 00  |................|
            000002a0  06 00 00 00 18 00 00 00  fb 00 00 00 00 00 00 00  |................|
            000002b0  06 00 00 00 18 00 00 00  1f 00 00 00 00 00 00 00  |................|
            000002c0  07 00 00 00 18 00 00 00  35 00 00 00 00 00 00 00  |........5.......|
            000002d0  02 00 00 00 18 00 00 00  22 00 00 00 00 00 00 00  |........".......|
            000002e0  05 00 00 00 18 00 00 00  76 00 00 00 00 00 00 00  |........v.......|
            000002f0  02 00 00 00 18 00 00 00  3a 00 00 00 00 00 00 00  |........:.......|
            00000300  07 00 00 00 18 00 00 00  04 00 00 00 00 00 00 00  |................|
            00000310  2a 00 00 00 00 00 00 00  0b 00 00 00 30 00 00 00  |*...........0...|
            00000320  47 00 00 00 00 00 00 00  0e 00 00 00 30 00 00 00  |G...........0...|
            00000330  4a 00 00 00 00 00 00 00  09 00 00 00 18 00 00 00  |J...............|
            00000340  04 00 00 00 00 00 00 00  2a 00 00 00 30 00 00 00  |........*...0...|
            00000350  45 00 00 00 00 00 00 00  17 00 00 00 30 00 00 00  |E...........0...|
            00000360  49 00 00 00 00 00 00 00  09 00 00 00 18 00 00 00  |I...............|
            00000370  03 00 00 00 00 00 00 00  13 00 00 00 18 00 00 00  |................|
            00000380  3e 00 00 00 00 00 00 00  06 00 00 00 18 00 00 00  |>...............|
            00000390  1a 00 00 00 00 00 00 00  04 00 00 00 18 00 00 00  |................|
            000003a0  44 00 00 00 00 00 00 00  06 00 00 00 18 00 00 00  |D...............|
            000003b0  1c 00 00 00 00 00 00 00  06 00 00 00 18 00 00 00  |................|
            000003c0  02 00 00 00 00 00 00 00  06 00 00 00 18 00 00 00  |................|
            000003d0  32 00 00 00 00 00 00 00  04 00 00 00 18 00 00 00  |2...............|
            000003e0  22 00 00 00 00 00 00 00  06 00 00 00 18 00 00 00  |"...............|
            000003f0  25 00 00 00 00 00 00 00  06 00 00 00 18 00 00 00  |%...............|
            00000400  4a 00 00 00 00 00 00 00  06 00 00 00 18 00 00 00  |J...............|
            00000410  01 00 00 00 00 00 00 00  05 00 00 00 24 00 00 00  |............$...|
            00000420  65 00 00 00 00 00 00 00  04 00 00 00 48 00 00 00  |e...........H...|
            00000430  08 00 00 00 00 00 00 00  04 00 00 00 18 00 00 00  |................|
            00000440  4e 00 00 00 00 00 00 00  06 00 00 00 18 00 00 00  |N...............|
            00000450  0b 00 00 00 00 00 00 00  13 00 00 00 18 00 00 00  |................|
            00000460  dd 00 00 00 00 00 00 00  0b 00 00 00 18 00 00 00  |................|
            00000470  de 00 00 00 00 00 00 00  05 00 00 00 18 00 00 00  |................|
            00000480  20 00 00 00 00 00 00 00  01 00 00 00 24 00 00 00  | ...........$...|
            00000490  af 00 7f 02 19 00 01 00  00 00                    |..........|
            """;

    @Test
    public void testFontID() {
        DataBuffer data = DataBuffer.wrap(0x03, 0x00, 0x03, 0x0c);
        FontID fontID = new FontID(data);
        assertEquals(3, fontID.getFamilyNumber());
        assertEquals(FontFamily.GENEVA, fontID.getFamily());
        assertFalse(fontID.isOutline());
        assertFalse(fontID.isShadow());
        assertFalse(fontID.isUnderline());
        assertTrue(fontID.isBold());
        assertTrue(fontID.isItalic());
        assertEquals(12, fontID.getSize());
    }

    @Test
    public void testStyleItem() {
        DataBuffer data = DataBuffer.wrap(0x78, 0x56, 0x34, 0x12, 0xff, 0xfe, 0xfd, 0xfc);
        StyleItem styleItem = new StyleItem(data);
        assertEquals(0x12345678, styleItem.length());
        assertEquals(0xfcfdfeff, styleItem.offset());
        assertFalse(styleItem.isUnused());
    }

    @Test
    public void testTabItem() {
        DataBuffer data = DataBuffer.wrap(0x00, 0x00, 0x05, 0x01);
        TabItem tabItem = new TabItem(data);
        assertEquals(0x0000, tabItem.tabKind());
        assertEquals(0x0105, tabItem.tabData());
    }

    @Test
    public void testTEStyle() {
        DataBuffer data = DataBuffer.wrap(0x03, 0x00, 0x03, 0x0c, 0x34, 0x12, 0x78, 0x56, 0x00, 0x00, 0x00, 0x00);
        TEStyle teStyle = new TEStyle(data);
        assertEquals(3, teStyle.fontID().getFamilyNumber());
        assertEquals(FontFamily.GENEVA, teStyle.fontID().getFamily());
        assertEquals(12, teStyle.fontID().getSize());
        assertEquals(0x1234, teStyle.foreColor());
        assertEquals(0x5678, teStyle.backColor());
        assertEquals(0, teStyle.userData());
    }

    @Test
    public void testTEFormat() {
        final int start = 0x1ca;
        final int length = 0x2c6;
        byte[] dataBytes = HexDumpUtil.loadByteSampleFromText(RESOURCE_FORK_WITH_TEFORMAT_DATA);
        DataBuffer data = DataBuffer.wrap(dataBytes);
        TEFormat teFormat = new TEFormat(data.slice(start, length));
        assertEquals(0x0000, teFormat.version());
        // TERulers
        assertEquals(1, teFormat.theRulerList().size());
        TERuler teRuler = teFormat.theRulerList().getFirst();
        assertEquals(0x0000, teRuler.leftMargin());
        assertEquals(0x0000, teRuler.leftIndent());
        assertEquals(0x025d, teRuler.rightMargin());
        assertEquals(0x0000, teRuler.just());
        assertEquals(TERuler.Justification.LEFT, teRuler.getJustification());
        assertEquals(0x0000, teRuler.extraLS());
        assertEquals(0x00000000, teRuler.userData());
        assertEquals(0x0040, teRuler.regularTab());
        assertTrue(teRuler.theTabs().isEmpty());
        assertFalse(teRuler.noTabsSet());
        // TEStyles
        assertEquals(9, teFormat.theStyleList().size());
        TEStyle teStyle = teFormat.theStyleList().getFirst();
        assertEquals(0xfffe, teStyle.fontID().getFamilyNumber());
        assertEquals(0x00, teStyle.fontID().getStyle());
        assertEquals(0x08, teStyle.fontID().getSize());
        assertEquals(0x0000, teStyle.foreColor());
        assertEquals(0xffff, teStyle.backColor());
        // StyleItems
        assertEquals(0x47, teFormat.theStyles().size());
        assertEquals(new StyleItem(0x4d, 0x00), teFormat.theStyles().get(0));
        assertEquals(new StyleItem(0x07, 0x18), teFormat.theStyles().get(1));
    }
}
