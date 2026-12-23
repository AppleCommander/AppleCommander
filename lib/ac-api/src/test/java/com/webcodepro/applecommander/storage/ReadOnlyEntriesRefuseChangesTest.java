/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2026 by Robert Greene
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
package com.webcodepro.applecommander.storage;

import com.webcodepro.applecommander.storage.os.cpm.CpmFileEntry;
import com.webcodepro.applecommander.storage.os.nakedos.NakedosFileEntry;
import com.webcodepro.applecommander.storage.os.rdos.RdosFileEntry;
import com.webcodepro.applecommander.testconfig.TestConfig;
import org.applecommander.source.Source;
import org.applecommander.source.Sources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/// RDOS, CP/M and NakedOS disks are read-only here (their disks say so through
/// canWriteFileData and canDeleteFile), but some of their entries' setters did nothing at all,
/// so a caller that did not check lost the change without a word. They now refuse.
public class ReadOnlyEntriesRefuseChangesTest {
    private final TestConfig config = TestConfig.getInstance();

    @Test
    public void rdosEntriesRefuseEveryChange() throws Exception {
        Source source = Sources.create(config.getDiskDir() + "/RDOSboot.dsk").orElseThrow();
        byte[] before = source.readAllBytes().asBytes();
        RdosFileEntry entry = first(source, RdosFileEntry.class);
        assertRefused(() -> entry.setFilename("NEW NAME"));
        assertRefused(() -> entry.setFiletype("T"));
        assertRefused(() -> entry.setLocked(true));
        assertRefused(entry::delete);
        assertRefused(() -> entry.setFileData(new byte[] { 1, 2, 3 }));
        assertRefused(() -> entry.setAddress(0x2000));
        assertRefused(() -> entry.getFormattedDisk().setFileData(entry, new byte[] { 1 }));
        entry.setLocked(false);    // RDOS has no lock, so unlocking is already true
        assertArrayEquals(before, source.readAllBytes().asBytes());
    }

    @Test
    public void cpmEntriesRefuseWritingData() throws Exception {
        Source source = Sources.create(config.getDiskDir() + "/CPMV233.DSK").orElseThrow();
        CpmFileEntry entry = first(source, CpmFileEntry.class);
        assertRefused(() -> entry.setFileData(new byte[] { 1, 2, 3 }));
        assertRefused(() -> entry.getFormattedDisk().setFileData(entry, new byte[] { 1 }));
    }

    @Test
    public void nakedosEntriesRefuseDeleting() throws Exception {
        Source source = Sources.create(config.getDiskDir() + "/Super-Mon-dev.dsk").orElseThrow();
        NakedosFileEntry entry = first(source, NakedosFileEntry.class);
        assertRefused(entry::delete);
    }

    private static void assertRefused(Executable change) {
        UnsupportedOperationException e = assertThrows(UnsupportedOperationException.class, change);
        assertTrue(e.getMessage().endsWith("disks here."), e.getMessage());
    }

    private static <T extends FileEntry> T first(Source source, Class<T> type) throws DiskException {
        List<FormattedDisk> disks = Disks.inspect(source).disks;
        for (FormattedDisk disk : disks) {
            for (FileEntry entry : disk.getFiles()) {
                if (type.isInstance(entry) && !entry.isDeleted()) {
                    return type.cast(entry);
                }
            }
        }
        throw new AssertionError("No " + type.getSimpleName() + " on the disk");
    }
}
