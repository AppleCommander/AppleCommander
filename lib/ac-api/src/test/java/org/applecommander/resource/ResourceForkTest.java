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

import org.applecommander.resource.ResourceFork.Header;
import org.applecommander.resource.ResourceFork.ResourceMap;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.HexDumpUtil;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class ResourceForkTest {
    private static final String RESOURCE_FORK_DATA = """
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
    public void testHeader() {
        byte[] dataBytes = HexDumpUtil.loadByteSampleFromText(RESOURCE_FORK_DATA);
        DataBuffer data = DataBuffer.wrap(dataBytes);
        Header header = ResourceFork.readHeader(data);
        assertEquals(0, header.rFileVersion());
        assertEquals(0x8c, header.rFileToMap());
        assertEquals(0x13e, header.rFileMapSize());
        assertEquals(128, header.rFileMemo().limit());
    }

    @Test
    public void testResourceMap() {
        byte[] dataBytes = HexDumpUtil.loadByteSampleFromText(RESOURCE_FORK_DATA);
        DataBuffer data = DataBuffer.wrap(dataBytes);
        Header header = ResourceFork.readHeader(data);
        ResourceMap map = ResourceFork.readResourceMap(header, data);
        assertEquals(0x00e080e4, map.mapNext());
        assertEquals(0x0003, map.mapFlag());
        assertEquals(0x0000008c, map.mapOffset());
        assertEquals(0x0000013e, map.mapSize());
        assertEquals(0x0074, map.mapToIndex());
        assertEquals(0x0003, map.mapFileNum());
        assertEquals(0xffe, map.mapID());
        assertEquals(0x0000000a, map.mapIndexSize());
        assertEquals(0x00000002, map.mapIndexUsed());
        assertEquals(0x000a, map.mapFreeListSize());
        assertEquals(0x0001, map.mapFreeListUsed());
        // mapFreeList
        assertEquals(10, map.mapFreeList().size());
        assertEquals(0x0000049a, map.mapFreeList().getFirst().blkOffset());
        assertEquals(0xfffffb65, map.mapFreeList().getFirst().blkLength());
        // mapIndex
        assertEquals(10, map.mapIndex().size());
        assertEquals(0x7001, map.mapIndex().get(0).resType());
        assertEquals(0x00000001, map.mapIndex().get(0).resID());
        assertEquals(0x8012, map.mapIndex().get(1).resType());
        assertEquals(0x00000001, map.mapIndex().get(1).resID());
    }

    @Test
    public void testFindTEFormat() {
        byte[] dataBytes = HexDumpUtil.loadByteSampleFromText(RESOURCE_FORK_DATA);
        DataBuffer data = DataBuffer.wrap(dataBytes);
        ResourceFork resources = ResourceFork.read(data);
        Optional<TEFormat> optional = resources.find(0x8012, 0x1, TEFormat::new);
        assertNotNull(optional);
        assertTrue(optional.isPresent());
    }
}
