package org.applecommander.os.dos;

import org.applecommander.device.Coordinate;
import org.applecommander.device.Coordinate.TrackAndSectorCoordinate;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.util.DataBuffer;

import java.util.ArrayList;
import java.util.List;

/// A helper class for common DOS routines.
public abstract class DOSHelper implements DOSConstants {
    public static void followCatalog(int track, int sector, TrackSectorDevice device, Visitor visitor) {
        List<TrackAndSectorCoordinate> visited = new ArrayList<>();
        while (track != 0) {
            // Prevent circular references
            TrackAndSectorCoordinate coordinate = Coordinate.trackAndSector(track, sector);
            if (visited.contains(coordinate)) {
                // TODO we should log a warning and continue
                break;
            }
            visited.add(coordinate);
            // Process
            ContinuationFlag flag = visitor.visit(track, sector);
            // Do as directed!
            if (flag == ContinuationFlag.CONTINUE) {
                DataBuffer catalog = device.readSector(track, sector);
                track = catalog.getUnsignedByte(CATALOG_NEXT_TRACK);
                sector = catalog.getUnsignedByte(CATALOG_NEXT_SECTOR);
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
        ContinuationFlag visit(int track, int sector);
    }
}
