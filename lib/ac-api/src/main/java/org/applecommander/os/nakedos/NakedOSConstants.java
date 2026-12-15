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
package org.applecommander.os.nakedos;

/// Common constants for NakedOS (part of Super-Mon).
///
/// See:
/// * [BitBucket](https://bitbucket.org/martin.haye/super-mon/src/master/) - original location, appears to have moved.
/// * [GitHub](https://github.com/micahcowan/martin-haye-super-mon) - alternate location, is a copy.
public interface NakedOSConstants {
    /// Location of catalog.
    int CATALOG_TRACK = 0;
    /// Location of the first catalog sector.
    /// NOTE: Documented as sectors A-C but is really 9-B.
    int CATALOG_FIRST_SECTOR = 9;
    /// Number of sectors needed for catalog.
    int CATALOG_SECTOR_COUNT = 3;
    int CATALOG_LAST_SECTOR = CATALOG_FIRST_SECTOR + CATALOG_SECTOR_COUNT - 1;
    /// Size of catalog, in bytes.
    int CATALOG_BYTES = 560;
    /// Offset into raw sector data for the catalog, in bytes.
    int CATALOG_OFFSET = 0xd0;
}
