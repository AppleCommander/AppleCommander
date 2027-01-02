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
package io.github.applecommander.acx.command;

import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import io.github.applecommander.acx.Main;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** {@code acx reorder} puts the named entries first. */
public class ReorderCommandTest {
    @TempDir
    Path work;

    @Test
    public void quitSystemBecomesTheFirstSystemFile() throws Exception {
        Path image = work.resolve("new.po");
        Path data = Files.write(work.resolve("data.bin"), new byte[100]);
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "140K", "-n", "TEST"));
        for (String name : List.of("BASIC.SYSTEM", "QUIT.SYSTEM")) {
            assertEquals(0, run("import", "-d", image.toString(), "--raw", "--name", name, "--type", "SYS", data.toString()));
        }
        assertEquals(0, run("mkdir", "-d", image.toString(), "APPS"));

        assertEquals(0, run("reorder", "-d", image.toString(), "QUIT.SYSTEM", "APPS"));

        assertEquals(List.of("QUIT.SYSTEM", "APPS", "BASIC.SYSTEM"), names(image));
    }

    @Test
    public void unknownNameFailsAndLeavesTheDisk() throws Exception {
        Path image = work.resolve("new.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "140K", "-n", "TEST"));
        byte[] before = Files.readAllBytes(image);

        assertNotEquals(0, run("reorder", "-d", image.toString(), "NOPE"));

        assertArrayEquals(before, Files.readAllBytes(image));
    }

    private static List<String> names(Path image) throws Exception {
        FormattedDisk disk = Disks.inspect(Sources.create(image.toFile()).orElseThrow()).disks.getFirst();
        return disk.getFiles().stream().filter(e -> !e.isDeleted()).map(FileEntry::getFilename).toList();
    }
    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }
}
