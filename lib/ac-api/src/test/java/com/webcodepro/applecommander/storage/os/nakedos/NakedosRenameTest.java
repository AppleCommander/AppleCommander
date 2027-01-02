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
package com.webcodepro.applecommander.storage.os.nakedos;

import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import org.applecommander.filestore.FileStores;
import org.applecommander.os.nakedos.NakedOSFileEntry;
import org.applecommander.os.nakedos.NakedOSFileStore;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.applecommander.source.Sources;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/// The older NakedOS classes (used by acx and the SWT app) rename through Super-Mon's symbol
/// table too, and show the symbol in the detail listing.
public class NakedosRenameTest {
    private static Source copyOfSuperMon() {
        Source source = Sources.create("src/test/resources/disks/Super-Mon-dev.dsk").orElseThrow();
        return DataBufferSource.create(source.readAllBytes().asBytes().clone(), "sm.dsk").get();
    }

    private static NakedosFileEntry file(Source source, String name) throws Exception {
        List<FormattedDisk> disks = Disks.inspect(source).disks;
        for (FileEntry entry : disks.getFirst().getFiles()) {
            if (entry.getFilename().equals(name)) return (NakedosFileEntry) entry;
        }
        throw new AssertionError(name);
    }

    @Test
    public void renameWritesTheSymbolAndKeepsTheNumber() throws Exception {
        Source source = copyOfSuperMon();
        NakedosFileEntry hello = file(source, "01");
        assertEquals("FHELLO", hello.getSymbolName());
        hello.setFilename("GREETING");
        assertEquals("01", hello.getFilename());
        assertEquals("GREETING", file(source, "01").getSymbolName());

        NakedOSFileStore reopened = (NakedOSFileStore) FileStores.inspect(source).fileStores.getFirst();
        assertEquals("GREETING", reopened.getRootDirectory().getTypedFiles(NakedOSFileEntry.class)
                .stream().filter(f -> f.getFileNumber() == 1).findFirst().orElseThrow().getName());
    }

    @Test
    public void ownNumberDoesNothingAndBadNamesAreRefused() throws Exception {
        Source source = copyOfSuperMon();
        byte[] before = source.readAllBytes().asBytes().clone();
        NakedosFileEntry hello = file(source, "01");
        hello.setFilename("01");
        assertArrayEquals(before, source.readAllBytes().asBytes());
        assertThrows(IllegalArgumentException.class, () -> hello.setFilename("COUT"));
        assertThrows(IllegalArgumentException.class, () -> hello.setFilename("HI.THERE"));
        assertArrayEquals(before, source.readAllBytes().asBytes());
    }

    @Test
    public void detailListingShowsTheSymbol() throws Exception {
        Source source = copyOfSuperMon();
        NakedosFileEntry hello = file(source, "01");
        List<String> detail = hello.getFileColumnData(FormattedDisk.FILE_DISPLAY_DETAIL);
        assertEquals("FHELLO", detail.getLast());
        assertEquals(detail.size(), hello.getFormattedDisk()
                .getFileColumnHeaders(FormattedDisk.FILE_DISPLAY_DETAIL).size());
    }
}
