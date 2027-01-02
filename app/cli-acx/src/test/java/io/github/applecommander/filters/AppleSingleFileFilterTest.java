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
package io.github.applecommander.filters;

import io.github.applecommander.acx.Main;
import org.applecommander.applesingle.AppleSingle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** {@code acx export --as} of a DOS 3.3 binary file keeps its load address as the ProDOS aux type. */
public class AppleSingleFileFilterTest {
    @TempDir
    Path work;

    @Test
    public void dosBinaryKeepsLoadAddress() throws IOException {
        Path disk = work.resolve("source.dsk");
        Path data = work.resolve("data.bin");
        byte[] bytes = new byte[300];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) i;
        Files.write(data, bytes);
        assertEquals(0, run("create", "-d", disk.toString(), "--dos"));
        assertEquals(0, run("import", "-d", disk.toString(), "--raw", "--type", "B", "--addr", "0x6000",
                "--name", "PROGRAM", data.toString()));

        Path exported = work.resolve("PROGRAM.as");
        assertEquals(0, run("export", "-d", disk.toString(), "--as", "-o", exported.toString(), "PROGRAM"));

        AppleSingle as = AppleSingle.read(exported);
        assertEquals(0x06, as.getProdosFileInfo().getFileType(), "BIN");
        assertEquals(0x6000, as.getProdosFileInfo().getAuxType(), "load address");
        assertArrayEquals(bytes, as.getDataFork());

        // Round trip: importing the AppleSingle file onto another DOS disk restores the address.
        Path target = work.resolve("target.dsk");
        assertEquals(0, run("create", "-d", target.toString(), "--dos"));
        assertEquals(0, run("import", "-d", target.toString(), "--as", exported.toString()));
        String listing = capture("ls", "--long", "-d", target.toString());
        assertTrue(listing.contains("A=$6000"), listing);
    }

    @Test
    public void dosTextHasNoAuxType() throws IOException {
        Path disk = work.resolve("text.dsk");
        Path data = work.resolve("data.txt");
        Files.writeString(data, "HELLO\n");
        assertEquals(0, run("create", "-d", disk.toString(), "--dos"));
        assertEquals(0, run("import", "-d", disk.toString(), "--text-high", "--name", "NOTE", data.toString()));

        Path exported = work.resolve("NOTE.as");
        assertEquals(0, run("export", "-d", disk.toString(), "--as", "-o", exported.toString(), "NOTE"));

        AppleSingle as = AppleSingle.read(exported);
        assertEquals(0x04, as.getProdosFileInfo().getFileType(), "TXT");
        assertEquals(0, as.getProdosFileInfo().getAuxType());
    }

    private static int run(String... args) {
        CommandLine cmd = new CommandLine(new Main());
        cmd.setCaseInsensitiveEnumValuesAllowed(true);
        return cmd.execute(args);
    }

    private static String capture(String... args) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(out);
            assertEquals(0, run(args));
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
