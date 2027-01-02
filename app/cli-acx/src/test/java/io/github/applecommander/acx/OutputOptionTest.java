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
package io.github.applecommander.acx;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** The global {@code acx --output <file>} sends a command's standard output to a file. */
public class OutputOptionTest {
    @TempDir
    Path work;

    private Path makeDisk() throws IOException {
        Path disk = work.resolve("out.po");
        Path data = work.resolve("data.bin");
        byte[] bytes = new byte[256];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) i;
        Files.write(data, bytes);
        assertEquals(0, AcxRun.of("create", "-d", disk.toString(), "--prodos", "-n", "OUTPUT").exitCode());
        assertEquals(0, AcxRun.of("import", "-d", disk.toString(), "--raw", "--type", "BIN", "--addr", "0x2000",
                "--name", "PROGRAM", data.toString()).exitCode());
        return disk;
    }

    @Test
    public void listingGoesToFileAsUtf8WithoutBom() throws IOException {
        Path disk = makeDisk();
        Path listing = work.resolve("listing.txt");

        AcxRun run = AcxRun.of("--output", listing.toString(), "ls", "-d", disk.toString());

        assertEquals(0, run.exitCode(), run.stderr());
        assertEquals("", run.stdout(), "nothing on the console");
        byte[] bytes = Files.readAllBytes(listing);
        assertFalse(bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF,
                "no byte order mark");
        String text = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(text.contains("PROGRAM"), text);
        assertEquals(AcxRun.of("ls", "-d", disk.toString()).stdout(), text, "same text as the console");
    }

    @Test
    public void appendAddsToTheFile() throws IOException {
        Path disk = makeDisk();
        Path report = work.resolve("report.txt");
        Files.writeString(report, "old\n");

        assertEquals(0, AcxRun.of("--output", report.toString(), "info", "-d", disk.toString()).exitCode());
        String info = Files.readString(report);
        assertFalse(info.startsWith("old"), "replaced without --append");

        assertEquals(0, AcxRun.of("--output", report.toString(), "--append", "ls", "-d", disk.toString()).exitCode());
        String both = Files.readString(report);
        assertTrue(both.startsWith(info), "kept the first command's output");
        assertTrue(both.substring(info.length()).contains("PROGRAM"), both);
    }

    @Test
    public void exportedBytesPassThroughUnchanged() throws IOException {
        Path disk = makeDisk();
        Path exported = work.resolve("program.bin");

        assertEquals(0, AcxRun.of("--output", exported.toString(), "export", "-d", disk.toString(), "--raw",
                "PROGRAM").exitCode());

        assertArrayEquals(Files.readAllBytes(work.resolve("data.bin")), Files.readAllBytes(exported));
    }

    @Test
    public void helpGoesToTheFile() throws IOException {
        Path help = work.resolve("help.txt");

        assertEquals(0, AcxRun.of("--output", help.toString(), "ls", "--help").exitCode());

        assertTrue(Files.readString(help).contains("--globs"));
    }

    @Test
    public void unwritableFileFails() throws IOException {
        Path disk = makeDisk();
        Path missing = work.resolve("no-such-folder").resolve("listing.txt");

        AcxRun run = AcxRun.of("--output", missing.toString(), "ls", "-d", disk.toString());

        assertEquals(1, run.exitCode());
        assertTrue(run.stderr().contains("Unable to write output file"), run.stderr());
        assertEquals("", run.stdout());
    }

    @Test
    public void usageErrorCreatesNoFile() {
        Path listing = work.resolve("listing.txt");

        AcxRun run = AcxRun.of("--output", listing.toString(), "ls", "--no-such-option");

        assertEquals(2, run.exitCode());
        assertFalse(Files.exists(listing));
    }
}
