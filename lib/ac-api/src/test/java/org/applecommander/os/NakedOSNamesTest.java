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
package org.applecommander.os;

import com.webcodepro.applecommander.storage.os.nakedos.NakedosFormatDisk;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.FileStoreOrganization;
import org.applecommander.filestore.FileStores;
import org.applecommander.os.nakedos.NakedOSDirectory;
import org.applecommander.os.nakedos.NakedOSFileEntry;
import org.applecommander.os.nakedos.NakedOSFileStore;
import org.applecommander.os.nakedos.NakedOSFileStoreFactory;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * NakedOS keeps no names in its catalog: a file is DFxx (or a symbol from
 * Supermon's symbol table; see NakedOSSymbolNamesTest). Names that cannot be
 * stored are refused instead of dropped, hexadecimal DFxx names choose the file number, and the older API's
 * format says it cannot format instead of doing nothing.
 */
public class NakedOSNamesTest {
    private NakedOSDirectory newDirectory() {
        NakedOSFileStore fileStore = FileStores.get(NakedOSFileStoreFactory.class)
                .create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        return fileStore.getRootDirectory();
    }

    @Test
    public void hexadecimalNameChoosesTheFileNumber() {
        NakedOSFileEntry file = newDirectory().createFile("DF1A");
        assertEquals(0x1A, file.getFileNumber());
        assertEquals("DF1A", file.getName());
    }

    @Test
    public void fileNumberOfAcceptsOnlyUsableNumbers() {
        assertEquals(Optional.of(0x50), NakedOSFileEntry.fileNumberOf("df50"));
        assertEquals(Optional.empty(), NakedOSFileEntry.fileNumberOf("DF00"));
        assertEquals(Optional.empty(), NakedOSFileEntry.fileNumberOf("DFFE"));
        assertEquals(Optional.empty(), NakedOSFileEntry.fileNumberOf("HELLO"));
    }

    @Test
    public void anotherFilesNumberIsRefused() {
        NakedOSFileEntry file = newDirectory().createFile("DF30");
        String name = file.getName();   // a new disk calls DF30 GOODMON
        file.setName(name);   // its own name: fine
        UnsupportedOperationException e = assertThrows(UnsupportedOperationException.class,
                () -> file.setName("DF31"));
        assertTrue(e.getMessage().contains(name), e.getMessage());
        assertEquals(name, file.getName());
    }

    @Test
    public void olderApiFormatSaysItCannotFormat() {
        TrackSectorDevice device = newDirectory().getFileStore().get(TrackSectorDevice.class).orElseThrow();
        assertThrows(UnsupportedOperationException.class,
                () -> NakedosFormatDisk.create("blank.dsk", device));
    }
}
