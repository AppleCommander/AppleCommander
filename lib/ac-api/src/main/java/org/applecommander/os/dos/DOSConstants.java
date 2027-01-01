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

import org.applecommander.capability.Capability;

import java.util.EnumSet;
import java.util.Set;

public interface DOSConstants {
    int STANDARD_CATALOG_TRACK = 17;
    int STANDARD_VTOC_SECTOR = 0;

    int NEXT_TRACK = 1;
    int NEXT_SECTOR = 2;

    int VTOC_RELEASE_NUMBER = 3;
    int VTOC_VOLUME_NUMBER = 6;
    int VTOC_TRACKS_PER_DISK = 0x34;
    int VTOC_SECTORS_PER_TRACK = 0x35;
    int VTOC_BITMAP_BASE = 0x38;

    int CATALOG_FIRST_ENTRY = 0x0b;

    int ENTRY_TS_TRACK = 0x00;
    int ENTRY_TS_SECTOR = 0x01;
    int ENTRY_FILE_TYPE = 0x02;
    int ENTRY_FILE_NAME = 0x03;
    int ENTRY_NAME_LENGTH = 30;
    int ENTRY_SECTORS = 0x21;
    int ENTRY_LENGTH = 0x23;

    int TS_OFFSET = 0x05;
    int TS_FIRST_PAIR = 0x0c;

    Set<Capability> CAPABILITIES = EnumSet.of(Capability.SUPPORTS_DELETED_FILES, Capability.DELETE_FILES,
                                              Capability.WRITE_FILES, Capability.CREATE_FILES);
}
