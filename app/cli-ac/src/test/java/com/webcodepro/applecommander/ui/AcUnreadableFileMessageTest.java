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
package com.webcodepro.applecommander.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/// The message for an input file `ac -p` cannot read comes from the UI bundle.
public class AcUnreadableFileMessageTest {
    @Test
    public void unreadableInputFileIsReportedFromTheBundle(@TempDir Path folder) {
        String missing = folder.resolve("missing.bin").toString();
        IOException e = assertThrows(IOException.class,
                () -> ac.putFile(missing, folder.resolve("disk.dsk").toString(), "HELLO", "BIN", "0x2000"));
        assertEquals(UiBundle.getInstance().format("CommandLineUnableToReadFile", missing), e.getMessage());
        assertEquals("Unable to read input file named " + missing + ".", e.getMessage());
    }
}
