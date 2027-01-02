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
package org.applecommander.archive.shrinkit;

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.ShrinkitSourceFactory;
import org.applecommander.archive.shrinkit.ShrinkitArchiveWriter.FileRecord;
import org.applecommander.shrinkit.HeaderBlock;
import org.applecommander.shrinkit.NuFileArchive;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GS/OS file archives separate folders with ":" (the record's file system info says
 * which character). The unpacker split names only on "/", so every file of such an
 * archive landed in the root folder: past 51 files it failed ("Unable to allocate
 * another file entry in root directory!") and the archive was not recognized, and files
 * of the same name in different folders collided.
 */
public class ShrinkitFoldersTest {
    private static byte[] archive(char separator) {
        ShrinkitArchiveWriter writer = new ShrinkitArchiveWriter().separator(separator);
        writer.addFile(file("Finder.Data", "ROOT"));
        for (String folder : new String[] { "Fonts", "Tools" }) {
            writer.addFile(file(folder + "/Finder.Data", folder.toUpperCase()));
            for (int i = 1; i <= 30; i++) {
                writer.addFile(file(folder + "/File" + i, folder + " " + i));
            }
        }
        writer.addFile(file("Fonts/Sub/Deep", "DEEP"));
        return writer.toNuFX();
    }

    private static FileRecord file(String path, String text) {
        return new FileRecord(path, 0xe3, 0x04, 0x0000, null, null, text.getBytes(StandardCharsets.US_ASCII), null);
    }

    private static Optional<FileEntry> find(List<FileEntry> files, String name) {
        return files.stream().filter(f -> f.getFilename().equalsIgnoreCase(name)).findFirst();
    }

    private static String text(FileEntry entry) {
        return new String(entry.getFileData(), StandardCharsets.US_ASCII);
    }

    @ParameterizedTest
    @ValueSource(chars = { ':', '/' })
    public void foldersAreKeptWhateverTheSeparator(char separator) throws Exception {
        byte[] nufx = archive(separator);
        HeaderBlock first = new NuFileArchive(new ByteArrayInputStream(nufx)).getHeaderBlocks().get(1);
        assertEquals(separator, first.getFileSysInfo());
        assertEquals("Fonts" + separator + "Finder.Data", first.getFilename());

        Source source = DataBufferSource.create(nufx, "archive.shk").get();
        Source unpacked = new ShrinkitSourceFactory().fromSource(source).orElseThrow(
                () -> new AssertionError("an archive of 63 files in folders is recognized"));
        FormattedDisk disk = Disks.inspect(unpacked).disks.getFirst();
        List<FileEntry> root = disk.getFiles();
        assertEquals(3, root.size(), "Finder.Data and two folders in the root");
        assertEquals("ROOT", text(find(root, "Finder.Data").orElseThrow()));
        for (String folder : new String[] { "Fonts", "Tools" }) {
            DirectoryEntry dir = (DirectoryEntry) find(root, folder).orElseThrow();
            List<FileEntry> files = dir.getFiles();
            assertEquals(folder.toUpperCase(), text(find(files, "Finder.Data").orElseThrow()));
            assertEquals(folder + " 30", text(find(files, "File30").orElseThrow()));
        }
        DirectoryEntry fonts = (DirectoryEntry) find(root, "Fonts").orElseThrow();
        DirectoryEntry sub = (DirectoryEntry) find(fonts.getFiles(), "Sub").orElseThrow();
        assertEquals("DEEP", text(find(sub.getFiles(), "Deep").orElseThrow()));
    }
}
