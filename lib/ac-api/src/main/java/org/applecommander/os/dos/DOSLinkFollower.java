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
package org.applecommander.os.dos;

import org.applecommander.device.Coordinate;
import org.applecommander.device.Coordinate.TrackAndSectorCoordinate;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;

/// A helper class to follow the typical DOS links (VTOC/Catalog and Track/Sector List).
/// It tracks which sectors have been visited and prevents cirular references.
public class DOSLinkFollower implements DOSConstants {
    private final TrackSectorDevice device;
    private final List<TrackAndSectorCoordinate> visited = new ArrayList<>();

    public DOSLinkFollower(TrackSectorDevice device) {
        this.device = device;
    }

    public void follow(int track, int sector, Visitor visitor) {
        while (track != 0) {
            // Prevent circular references
            TrackAndSectorCoordinate coordinate = Coordinate.trackAndSector(track, sector);
            if (visited.contains(coordinate)) {
                // TODO we should log a warning and continue
                break;
            }
            visited.add(coordinate);
            // Process
            DataBuffer data = device.readSector(track, sector);
            ContinuationFlag flag = visitor.visit(track, sector, data);
            // Do as directed!
            if (flag == ContinuationFlag.CONTINUE) {
                track = data.getUnsignedByte(NEXT_TRACK);
                sector = data.getUnsignedByte(NEXT_SECTOR);
                if (!device.getGeometry().isValid(track, sector)) {
                    // TODO we should log a warning and continue
                    break;
                }
            }
            else {
                break;
            }
        }
    }

    public enum ContinuationFlag {
        CONTINUE, FINISH
    }
    public interface Visitor {
        ContinuationFlag visit(int track, int sector, DataBuffer data);
    }
}
