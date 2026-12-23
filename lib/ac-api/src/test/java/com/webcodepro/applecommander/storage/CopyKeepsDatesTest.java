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
package com.webcodepro.applecommander.storage;

import com.webcodepro.applecommander.storage.os.pascal.PascalFileEntry;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.applesingle.AppleSingle;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.WritableDirectory;
import org.applecommander.source.DataBufferSource;
import org.applecommander.transfer.ProdosAttributes;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/// A file copied between disks through `createFrom` (as the JavaFX application's drag
/// between windows does, by way of AppleSingle) keeps its dates where the target disk
/// stores them, and its locked flag. Disks are made in code.
public class CopyKeepsDatesTest {
    // ProDOS keeps minutes; Pascal keeps days.
    private static final Date CREATED = date(1987, 3, 14, 9, 26);
    private static final Date MODIFIED = date(1991, 11, 2, 17, 45);

    @Test
    public void prodosToProdosKeepsCreationAndModificationDates() throws Exception {
        ProdosFormatDisk source = prodosDisk("SOURCE");
        ProdosFileEntry original = source.createFile();
        original.setFilename("DATED");
        original.setFiletype("BIN");
        original.setAuxiliaryType(0x2000);
        original.setFileData(new byte[] { 0x60 });
        original.setCreationDate(CREATED);
        original.setLastModificationDate(MODIFIED);

        ProdosFormatDisk target = prodosDisk("TARGET");
        copyByAppleSingle(new DiskFileStoreAdapter(source), new DiskFileStoreAdapter(target));

        ProdosFileEntry copy = (ProdosFileEntry) target.getFiles().getFirst();
        assertEquals("DATED", copy.getFilename());
        assertEquals(CREATED, copy.getCreationDate());
        assertEquals(MODIFIED, copy.getLastModificationDate());
        assertEquals(0x2000, copy.getAuxiliaryType());
        assertArrayEquals(new byte[] { 0x60 }, copy.getFileData());
        assertFalse(copy.isLocked());
    }

    @Test
    public void copyWithoutDatesGetsTodaysDates() throws Exception {
        ProdosFormatDisk target = prodosDisk("TARGET");
        WritableDirectory directory = (WritableDirectory) new DiskFileStoreAdapter(target).getRootDirectory();
        Date before = new Date(System.currentTimeMillis() - 120_000);
        directory.createFrom(ProdosAttributes.builder().name("UNDATED").BIN(0x0300)
                .dataFork(new byte[] { 0x60 }).get());
        ProdosFileEntry copy = (ProdosFileEntry) target.getFiles().getFirst();
        assertTrue(copy.getCreationDate().after(before));
        assertTrue(copy.getLastModificationDate().after(before));
    }

    @Test
    public void pascalModificationDateIsKeptBothWays() throws Exception {
        ProdosFormatDisk prodos = prodosDisk("PRODOS");
        WritableDirectory prodosRoot = (WritableDirectory) new DiskFileStoreAdapter(prodos).getRootDirectory();
        prodosRoot.createFrom(ProdosAttributes.builder().name("NOTES").TXT()
                .creation(CREATED).modification(MODIFIED)
                .dataFork("HELLO\r".getBytes()).get());

        PascalFormatDisk pascal = pascalDisk();
        copyByAppleSingle(new DiskFileStoreAdapter(prodos), new DiskFileStoreAdapter(pascal));
        PascalFileEntry onPascal = (PascalFileEntry) pascal.getFiles().stream()
                .filter(entry -> !entry.isDeleted()).findFirst().orElseThrow();
        assertEquals(day(MODIFIED), onPascal.getModificationDate());

        ProdosFormatDisk back = prodosDisk("BACK");
        copyByAppleSingle(new DiskFileStoreAdapter(pascal), new DiskFileStoreAdapter(back));
        ProdosFileEntry onProdos = (ProdosFileEntry) back.getFiles().getFirst();
        assertEquals(day(MODIFIED), onProdos.getLastModificationDate());
    }

    @Test
    public void lockedFlagIsKeptWhateverTheOtherAccessBits() throws Exception {
        ProdosFormatDisk source = prodosDisk("SOURCE");
        WritableDirectory root = (WritableDirectory) new DiskFileStoreAdapter(source).getRootDirectory();
        // $E3 has the backup bit; $C3 does not; $21 and $01 are locked.
        root.createFrom(ProdosAttributes.builder().name("BACKED.UP").TXT().access(0xe3).dataFork(new byte[1]).get());
        root.createFrom(ProdosAttributes.builder().name("PLAIN").TXT().access(0xc3).dataFork(new byte[1]).get());
        root.createFrom(ProdosAttributes.builder().name("LOCKED").TXT().access(0x21).dataFork(new byte[1]).get());
        root.createFrom(ProdosAttributes.builder().name("READ.ONLY").TXT().access(0x01).dataFork(new byte[1]).get());

        ProdosFormatDisk target = prodosDisk("TARGET");
        copyByAppleSingle(new DiskFileStoreAdapter(source), new DiskFileStoreAdapter(target));
        assertFalse(prodosFile(target, "BACKED.UP").isLocked());
        assertFalse(prodosFile(target, "PLAIN").isLocked());
        assertTrue(prodosFile(target, "LOCKED").isLocked());
        assertTrue(prodosFile(target, "READ.ONLY").isLocked());
    }

    private static ProdosFileEntry prodosFile(ProdosFormatDisk disk, String name) throws DiskException {
        return (ProdosFileEntry) disk.getFiles().stream()
                .filter(entry -> entry.getFilename().equals(name)).findFirst().orElseThrow();
    }

    /// Copy every file of the source's root to the target's root as the JavaFX drag does:
    /// each file becomes AppleSingle bytes, read back into ProDOS attributes for createFrom.
    private static void copyByAppleSingle(DiskFileStoreAdapter from, DiskFileStoreAdapter to) throws IOException {
        WritableDirectory target = (WritableDirectory) to.getRootDirectory();
        for (FileEntry entry : from.getRootDirectory().getFiles()) {
            if (entry.isDeleted()) continue;
            ProdosAttributes attributes = entry.getProdosAttributes();
            AppleSingle.Builder builder = AppleSingle.builder()
                    .realName(attributes.name())
                    .access(attributes.access())
                    .auxType(attributes.auxType())
                    .fileType(attributes.fileType())
                    .dataFork(entry.getDataFork().asBytes());
            if (attributes.creation() != null) builder.creationDate(attributes.creation().toInstant());
            if (attributes.modified() != null) builder.modificationDate(attributes.modified().toInstant());
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            builder.build().save(bytes);
            target.createFrom(ProdosAttributes.from(AppleSingle.read(bytes.toByteArray())));
        }
    }

    private static ProdosFormatDisk prodosDisk(String name) {
        return ProdosFormatDisk.create(name.toLowerCase() + ".po", name,
                new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, name).get(),
                        BlockDevice.STANDARD_BLOCK_SIZE))[0];
    }

    private static PascalFormatDisk pascalDisk() {
        return (PascalFormatDisk) PascalFormatDisk.create("pascal.po", "PASCAL",
                new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "pascal").get(),
                        BlockDevice.STANDARD_BLOCK_SIZE))[0];
    }

    private static Date date(int year, int month, int day, int hour, int minute) {
        return Date.from(LocalDateTime.of(year, month, day, hour, minute).atZone(ZoneId.systemDefault()).toInstant());
    }

    private static Date day(Date date) {
        LocalDateTime time = LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        return date(time.getYear(), time.getMonthValue(), time.getDayOfMonth(), 0, 0);
    }
}
