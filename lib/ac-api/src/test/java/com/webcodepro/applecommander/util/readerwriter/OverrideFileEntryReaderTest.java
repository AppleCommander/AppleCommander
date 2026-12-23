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
package com.webcodepro.applecommander.util.readerwriter;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** An override reader passes through what it does not override, aux type included. */
public class OverrideFileEntryReaderTest {
    /** A file with aux type $DB07 and 9,000 bytes, as a ProDOS reader would report it. */
    static final FileEntryReader FINDER = new FileEntryReader() {
        @Override public Optional<String> getFilename() { return Optional.of("Finder"); }
        @Override public Optional<String> getProdosFiletype() { return Optional.of("S16"); }
        @Override public Optional<Integer> getBinaryLength() { return Optional.of(9000); }
        @Override public Optional<Integer> getAuxiliaryType() { return Optional.of(0xdb07); }
    };

    @Test
    public void auxTypeComesFromTheParent() {
        FileEntryReader renamed = OverrideFileEntryReader.builder().filename("Start").build(FINDER);

        assertEquals(Optional.of("Start"), renamed.getFilename());
        assertEquals(Optional.of(0xdb07), renamed.getAuxiliaryType());
        assertEquals(Optional.of(9000), renamed.getBinaryLength());
    }

    @Test
    public void overriddenAuxTypeWins() {
        FileEntryReader changed = OverrideFileEntryReader.builder().auxiliaryType(Optional.of(0x1234)).build(FINDER);

        assertEquals(Optional.of(0x1234), changed.getAuxiliaryType());
    }
}
