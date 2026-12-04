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

/// Identifies the `FontFamily` by ID.
/// Taken from Apple IIGS Technical Note #41, and Apple IIGS Toolbox
/// Reference, Volume 1, chapter 8 (Font Manager).
///
/// Notes:
/// * Shaston was the default system UI font.
/// * Monaco was the default fixed-width font.
/// * The default monospace and proportional fonts are *not* system fonts,
///   but are included so tools can pick an "I don't care" type font (or if
///   fonts don't apply, but general type of font can be identified).
public enum FontFamily {
    CHICAGO(0xfffd, false, "Chicago"),
    SHASTON(0xfffe, false, "Shaston"),
    NEW_YORK(2, false, "New York"),
    GENEVA(3, false, "Geneva"),
    MONACO(4, true, "Monaco"),
    VENICE(5, false, "Venice"),
    LONDON(6, false, "London"),
    ATHENS(7, false, "Athens"),
    SAN_FRANCISCO(8, false, "San Francisco"),
    TORONTO(9, false, "Toronto"),
    CAIRO(11, false, "Cairo"),
    LOS_ANGELES(12, false, "Los Angeles"),
    ZAPF_DINGBATS(13, false, "Zapf Dingbats"),
    BOOKMAN(14, false, "Bookman"),
    HELVETICA_NARROW(15, false, "Helvetica Narrow"),
    PALATINO(16, false, "Palatino"),
    ZAPF_CHANCERY(18, false, "Zapf Chancery"),
    TIMES(20, false, "Times"),
    HELVETICA(21, false, "Helvetica"),
    COURIER(22, true, "Courier"),
    SYMBOL(23, false, "Symbol"),
    TALIESIN(24, false, "Taliesin"),
    AVANT_GARDE(33, false, "Avant Garde"),
    NEW_CENTURY_SCHOOLBOOK(34, false, "New Century Schoolbook"),
    DEFAULT_MONOSPACE(0x8000, true, "Monospace"),
    DEFAULT_PROPORTIONAL(0x8001, false, "Proportional");

    public final int id;
    public final boolean fixedWidth;
    public final String text;

    FontFamily(int id, boolean fixedWidth, String text) {
        this.id = id;
        this.fixedWidth = fixedWidth;
        this.text = text;
    }
}
