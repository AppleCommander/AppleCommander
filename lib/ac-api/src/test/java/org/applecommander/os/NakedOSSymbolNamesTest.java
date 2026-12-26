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

import org.applecommander.converter.NakedOSSymbolTable;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.FileStoreOrganization;
import org.applecommander.filestore.FileStores;
import org.applecommander.os.nakedos.NakedOSFileEntry;
import org.applecommander.os.nakedos.NakedOSFileStore;
import org.applecommander.os.nakedos.NakedOSFileStoreFactory;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.applecommander.source.Sources;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/// NakedOS file names live in Super-Mon's symbol table (files DF03 and DF04): file DFxx is
/// listed under the symbol whose value is $DFxx. Names given to files are written there.
public class NakedOSSymbolNamesTest {
    /// A new disk, with file DF30 added: Super-Mon's table names $DF30 GOODMON.
    private static NakedOSFileStore newDisk() {
        NakedOSFileStore fileStore = FileStores.get(NakedOSFileStoreFactory.class)
                .create(FileStoreOrganization.DISK_16SECTOR_DO, Map.of());
        fileStore.getRootDirectory().createFile("DF30").setDataFork(DataBuffer.wrap(new byte[600]));
        return fileStore;
    }

    private static NakedOSFileStore reopen(NakedOSFileStore fileStore) {
        Source source = fileStore.get(TrackSectorDevice.class).orElseThrow().get(Source.class).orElseThrow();
        Source copy = DataBufferSource.create(source.readAllBytes().asBytes().clone(), "copy.dsk").get();
        return (NakedOSFileStore) FileStores.inspect(copy).fileStores.getFirst();
    }

    private static NakedOSFileEntry file(NakedOSFileStore fileStore, int number) {
        return fileStore.getRootDirectory().getTypedFiles(NakedOSFileEntry.class).stream()
                .filter(f -> f.getFileNumber() == number).findFirst().orElseThrow();
    }

    @Test
    public void encodingMatchesTheNamesOnSuperMonsDisk() {
        // Every symbol on upstream's Super-Mon disk encodes back to the bits stored for it.
        Source source = Sources.create("src/test/resources/disks/Super-Mon-dev.dsk").orElseThrow();
        NakedOSFileStore fileStore = (NakedOSFileStore) FileStores.inspect(source).fileStores.getFirst();
        DataBuffer symtbl1 = file(fileStore, 3).getDataFork();
        DataBuffer symtbl2 = file(fileStore, 4).getDataFork();
        NakedOSSymbolTable table = fileStore.get(NakedOSSymbolTable.class).orElseThrow();
        int checked = 0;
        for (int slot = 0; slot < NakedOSSymbolTable.SLOTS; slot++) {
            int offset = slot * 5;
            int value = symtbl1.getUnsignedShort(offset);
            if (value == 0) continue;
            long stored = 0;
            for (int i = 0; i < 5; i++) stored |= (long) symtbl2.getUnsignedByte(offset + i) << (8 * i);
            stored |= (long) symtbl1.getUnsignedByte(offset + 4) << 40;
            String name = table.findEntry(value).orElseThrow().getSymbol();
            if (table.findEntry(value).orElseThrow().getAddress() != 0xd000 + offset) continue;
            assertEquals(stored, NakedOSSymbolTable.encode(name), name);
            checked++;
        }
        assertTrue(checked > 400, "checked " + checked);
    }

    @Test
    public void namesTheTableCannotHoldAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> NakedOSSymbolTable.encode("AB"));
        assertThrows(IllegalArgumentException.class, () -> NakedOSSymbolTable.encode("TENLETTERS"));
        assertThrows(IllegalArgumentException.class, () -> NakedOSSymbolTable.encode("HI.THERE"));
        assertThrows(IllegalArgumentException.class, () -> NakedOSSymbolTable.encode("123456789"));  // 54 bits
        assertEquals(NakedOSSymbolTable.encode("COUT"), NakedOSSymbolTable.encode("cout"));
    }

    @Test
    public void renameIsWrittenAndSurvivesReopening() {
        NakedOSFileStore fileStore = newDisk();
        NakedOSFileEntry goodmon = file(fileStore, 0x30);
        assertEquals("GOODMON", goodmon.getName());
        int symbols = countSymbols(fileStore);
        goodmon.setName("monitor2");
        assertEquals("MONITOR2", goodmon.getName());
        assertEquals(symbols, countSymbols(fileStore));

        NakedOSFileStore reopened = reopen(fileStore);
        assertEquals("MONITOR2", file(reopened, 0x30).getName());
        NakedOSSymbolTable table = reopened.get(NakedOSSymbolTable.class).orElseThrow();
        assertTrue(table.findEntry("GOODMON").isEmpty());
        // Super-Mon's table also calls $DF30 FGOODMON; that alias is kept.
        assertEquals(0xdf30, table.findEntry("FGOODMON").orElseThrow().getValue());
        assertChainsAreSound(reopened);
    }

    @Test
    public void ownNumberRemovesTheSymbol() {
        NakedOSFileStore fileStore = newDisk();
        file(fileStore, 0x30).setName("DF30");   // removes GOODMON and FGOODMON
        assertEquals("DF30", file(reopen(fileStore), 0x30).getName());
        assertChainsAreSound(reopen(fileStore));
    }

    @Test
    public void aNameAlreadyUsedIsRefusedAndNothingChanges() {
        NakedOSFileStore fileStore = newDisk();
        byte[] before = file(fileStore, 3).getDataFork().asBytes();
        NakedOSFileEntry goodmon = file(fileStore, 0x30);
        assertThrows(IllegalArgumentException.class, () -> goodmon.setName("COUT"));
        assertThrows(IllegalArgumentException.class, () -> goodmon.setName("NO.DOTS"));
        assertArrayEquals(before, file(fileStore, 3).getDataFork().asBytes());
        assertEquals("GOODMON", goodmon.getName());
    }

    @Test
    public void aNewFileKeepsItsName() {
        NakedOSFileStore fileStore = newDisk();
        NakedOSFileEntry created = fileStore.getRootDirectory().createFile("Game");
        created.setDataFork(DataBuffer.wrap(new byte[300]));
        NakedOSFileStore reopened = reopen(fileStore);
        NakedOSFileEntry found = file(reopened, created.getFileNumber());
        assertEquals("GAME", found.getName());
        assertChainsAreSound(reopened);
    }

    @Test
    public void aNewFileWithANameTheTableCannotHoldIsDFxx() {
        NakedOSFileStore fileStore = newDisk();
        NakedOSFileEntry created = fileStore.getRootDirectory().createFile("GAME.BIN");
        created.setDataFork(DataBuffer.wrap(new byte[300]));
        assertEquals(String.format("DF%02X", created.getFileNumber()), created.getName());
        NakedOSFileEntry cout = fileStore.getRootDirectory().createFile("COUT");
        cout.setDataFork(DataBuffer.wrap(new byte[10]));
        assertEquals(String.format("DF%02X", cout.getFileNumber()), cout.getName());
    }

    @Test
    public void aDiskWithoutATableRefusesNames() {
        NakedOSFileStore fileStore = newDisk();
        // Every new disk gets a symbol table; take one away by making DF03 too short to be one.
        file(fileStore, 3).setDataFork(DataBuffer.wrap(new byte[256]));
        file(fileStore, 4).setDataFork(DataBuffer.wrap(new byte[256]));
        NakedOSFileStore reopened = reopen(fileStore);
        NakedOSFileEntry goodmon = file(reopened, 0x30);
        assertEquals("DF30", goodmon.getName());
        assertThrows(UnsupportedOperationException.class, () -> goodmon.setName("MONITOR2"));
    }

    private static int countSymbols(NakedOSFileStore fileStore) {
        DataBuffer symtbl1 = file(fileStore, 3).getDataFork();
        int n = 0;
        for (int slot = 0; slot < NakedOSSymbolTable.SLOTS; slot++) {
            if (symtbl1.getUnsignedShort(slot * 5) != 0) n++;
        }
        return n;
    }

    /// Every link points at a used slot with the same hash, and each hash has one chain.
    private static void assertChainsAreSound(NakedOSFileStore fileStore) {
        DataBuffer symtbl1 = file(fileStore, 3).getDataFork();
        java.util.Set<Integer> targets = new java.util.HashSet<>();
        java.util.Map<Integer, Integer> roots = new java.util.HashMap<>();
        for (int slot = 0; slot < NakedOSSymbolTable.SLOTS; slot++) {
            int value = symtbl1.getUnsignedShort(slot * 5);
            int link = symtbl1.getUnsignedShort(slot * 5 + 2);
            if (value == 0 || link == 0) continue;
            int target = (link - 0xd000) / 5;
            assertEquals(0, (link - 0xd000) % 5);
            int targetValue = symtbl1.getUnsignedShort(target * 5);
            assertNotEquals(0, targetValue, "link to a free slot");
            assertEquals(NakedOSSymbolTable.hash(value), NakedOSSymbolTable.hash(targetValue));
            assertTrue(targets.add(target), "two links to one slot");
        }
        for (int slot = 0; slot < NakedOSSymbolTable.SLOTS; slot++) {
            int value = symtbl1.getUnsignedShort(slot * 5);
            if (value != 0 && !targets.contains(slot)) {
                assertNull(roots.put(NakedOSSymbolTable.hash(value), slot), "two chains for one hash");
            }
        }
    }
}
