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
package org.applecommander.device;

import org.applecommander.image.NibbleImage;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A nibble track is a loop. When a sector's data field starts near the end of
 * the track buffer, writing it must continue at the start of the buffer, the
 * way reading already does.
 */
public class NibbleSectorWrapTest {
    private static final int[] DATA_PROLOG = { 0xd5, 0xaa, 0xad };

    @Test
    public void writeSectorWhoseDataFieldWrapsAroundTheTrack() {
        Source source = DataBufferSource.create(NibbleImage.TRACK_SIZE * 35, "wrap.nib").get();
        NibbleImage image = new NibbleImage(source);
        TrackSectorDevice device = TrackSectorNibbleDevice.create(image, 16);
        device.format();

        // Turn track 0 so that sector 0's data field starts 100 bytes before the end
        // of the buffer: its 343 encoded bytes then run past the end.
        DataBuffer track = image.readTrackData(0);
        int addressAt = ((TrackSectorNibbleDevice) device).findSector(track, 0, 0);
        int dataAt = TrackSectorNibbleDevice.locateField(DATA_PROLOG, track, DataBuffer.create(0), addressAt);
        assertTrue(dataAt >= 0);
        int length = track.limit();
        int shift = Math.floorMod((length - 100) - dataAt, length);
        DataBuffer turned = DataBuffer.create(length);
        for (int i = 0; i < length; i++) {
            turned.putByte((i + shift) % length, track.getUnsignedByte(i));
        }
        image.writeTrackData(0, turned);

        byte[] pattern = new byte[256];
        for (int i = 0; i < pattern.length; i++) pattern[i] = (byte) (i * 7 + 3);
        device.writeSector(0, 0, DataBuffer.wrap(pattern));

        assertArrayEquals(pattern, device.readSector(0, 0).asBytes());
        // The neighboring sector is untouched.
        assertArrayEquals(new byte[256], device.readSector(0, 1).asBytes());
    }
}
