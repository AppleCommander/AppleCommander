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
