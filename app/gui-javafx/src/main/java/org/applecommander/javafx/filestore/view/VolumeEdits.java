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
package org.applecommander.javafx.filestore.view;

import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;

import java.util.Optional;

/// The volume changes the Information view offers: the volume name (a DOS 3.3 volume has
/// only a number) and the program a DOS 3.3 disk runs when it boots.
public final class VolumeEdits {
    private VolumeEdits() {}

    /// A writable DOS 3.3, ProDOS or Pascal disk can be renamed.
    public static boolean canRenameVolume(FormattedDisk disk) {
        return disk != null && disk.canCreateFile()
                && (disk instanceof DosFormatDisk || disk instanceof ProdosFormatDisk || disk instanceof PascalFormatDisk);
    }

    /// What the rename dialog starts with: the name, or a DOS 3.3 volume number.
    public static String currentName(FormattedDisk disk) {
        if (disk instanceof DosFormatDisk dos) return Integer.toString(dos.getVolumeNumber());
        String name = disk.getDiskName();
        return name.startsWith("/") ? name.substring(1).replaceAll("/$", "") : name;
    }

    /// The prompt for the rename dialog.
    public static String renamePrompt(FormattedDisk disk) {
        if (disk instanceof DosFormatDisk) return "A DOS 3.3 volume has no name, only a number. Volume number (1 to 254):";
        if (disk instanceof PascalFormatDisk) return "Volume name (up to 7 characters):";
        return "Volume name (up to 15 characters):";
    }

    /// Rename the volume. ProDOS and Pascal names are made valid the way file names are;
    /// a DOS 3.3 volume takes a number from 1 to 254.
    /// @throws IllegalArgumentException when the name or number cannot be used
    public static void renameVolume(FormattedDisk disk, String typed) {
        if (typed == null || typed.isBlank()) throw new IllegalArgumentException("A name is needed.");
        if (disk instanceof DosFormatDisk) {
            disk.setDiskName(typed);
            return;
        }
        String name = disk.getSuggestedFilename(typed.strip());
        if (disk instanceof PascalFormatDisk) name = name.substring(0, Math.min(name.length(), 7));
        disk.setDiskName(name);
    }

    /// The program a writable DOS 3.3 disk runs at boot, when it holds DOS.
    public static Optional<String> startupProgram(FormattedDisk disk) {
        if (disk instanceof DosFormatDisk dos && dos.canCreateFile()) return dos.getStartupProgram();
        return Optional.empty();
    }
}
