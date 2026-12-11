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

/// These are common utilities for AppleWorks documents.
public abstract class AppleWorksCommon {
    /// Given the version information, make a standard name with version information, if given.
    public static String makeVersionText(String name, int version) {
        if (version != 0) {
            int major = version / 10;
            int minor = version % 10;
            return String.format("%s v%d.%d", name, major, minor);
        }
        else {
            return name;
        }
    }
}
