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

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskFactory;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import io.github.applecommander.acx.Main;
import io.github.applecommander.acx.PrintExceptionMessageHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code acx create --nibble-order} writes a 35-track nibble image whose sectors the
 * operating system reaches through its usual skew, so files written to it read back
 * byte for byte when the image is opened again through {@link Disks#inspect}.
 */
public class CreateDiskNibbleOrderTest {
    @TempDir
    Path work;

    @Test
    public void dosNibbleOrderImageReadsBackWhatWasWritten() throws Exception {
        assertNibbleImageRoundTrip("--dos", DosFormatDisk.class);
    }

    @Test
    public void prodosNibbleOrderImageReadsBackWhatWasWritten() throws Exception {
        assertNibbleImageRoundTrip("--prodos", ProdosFormatDisk.class);
    }

    @Test
    public void nibbleOrderIsRefusedForAn800kDisk() {
        Path image = work.resolve("big.nib");
        Result create = run("create", "-d", image.toString(), "--prodos", "--nibble-order", "-s", "800K");
        assertNotEquals(0, create.exitCode, create.toString());
        assertTrue(create.err.contains("only available for 140K"), create.toString());
        assertFalse(Files.exists(image));
    }

    private void assertNibbleImageRoundTrip(String system, Class<? extends FormattedDisk> expected) throws Exception {
        Path image = work.resolve("new.nib");
        Result create = run("create", "-d", image.toString(), system, "--nibble-order", "-n", "NIBBLES");
        assertEquals(0, create.exitCode, create.toString());
        assertEquals(DiskConstants.APPLE_140KB_NIBBLE_DISK, Files.size(image), "35 tracks of 6,656 nibbles");

        // Two files that span many sectors on several tracks, so any sector-order mix-up shows.
        byte[] first = pattern(5000, 7);
        byte[] second = pattern(9000, 13);
        importFile(image, "FIRST", first);
        importFile(image, "SECOND", second);

        DiskFactory.Context ctx = Disks.inspect(Sources.create(image.toFile()).orElseThrow());
        assertEquals(1, ctx.disks.size(), "one reading of the disk");
        FormattedDisk disk = ctx.disks.getFirst();
        assertInstanceOf(expected, disk);
        assertArrayEquals(first, find(disk, "FIRST").getFileData());
        assertArrayEquals(second, find(disk, "SECOND").getFileData());
    }

    private void importFile(Path image, String name, byte[] data) throws Exception {
        Path file = work.resolve(name.toLowerCase() + ".bin");
        Files.write(file, data);
        Result put = run("import", "-d", image.toString(), "--raw", "-t", "BIN", "-a", "8192",
                "-n", name, file.toString());
        assertEquals(0, put.exitCode, put.toString());
    }

    private static FileEntry find(FormattedDisk disk, String name) throws Exception {
        return disk.getFiles().stream()
                .filter(f -> name.equals(f.getFilename()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(name + " is not in the catalog"));
    }

    /** Bytes that differ from sector to sector, so a misplaced sector cannot compare equal. */
    private static byte[] pattern(int length, int seed) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) {
            data[i] = (byte) (seed * i + (i >> 8) * 31 + seed);
        }
        return data;
    }

    private record Result(int exitCode, String out, String err) {}

    private static Result run(String... args) {
        StringWriter err = new StringWriter();
        CommandLine cmd = new CommandLine(new Main());
        cmd.setExecutionExceptionHandler(new PrintExceptionMessageHandler());
        cmd.setErr(new PrintWriter(err, true));
        PrintStream original = System.out;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
        int exitCode;
        try {
            exitCode = cmd.execute(args);
        } finally {
            System.setOut(original);
        }
        return new Result(exitCode, out.toString(StandardCharsets.UTF_8), err.toString());
    }
}
