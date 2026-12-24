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
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import io.github.applecommander.acx.Main;
import io.github.applecommander.acx.PrintExceptionMessageHandler;
import org.applecommander.device.BlockDevice;
import org.applecommander.source.Source;
import org.applecommander.util.DataBuffer;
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
 * One damaged file used to end an export of many files: the files after it were never
 * written (a damaged font on a IIgs system disk stopped the fonts after it). It is now
 * named and skipped, the rest are exported, and the exit code says a file was skipped.
 */
public class ExportContinuesAfterDamageTest {
    private static final String TEXT = "HELLO, WORLD\n".repeat(100);

    @TempDir
    Path work;

    @Test
    public void filesAfterADamagedOneAreStillExported() throws Exception {
        Path image = imageWithDamagedFileFirst();
        Path out = Files.createDirectory(work.resolve("out"));
        Result result = run("export", "-d", image.toString(), "--raw", "-o", out.toString());

        assertEquals(1, result.exitCode, result.toString());
        assertTrue(result.err.contains("Skipped BROKEN: File BROKEN is damaged: index block "), result.toString());
        assertTrue(result.err.contains("1 file(s) could not be exported."), result.toString());
        assertNull(exported(out, "BROKEN"), "nothing is left for the damaged file");
        assertEquals(TEXT, text(exported(out, "HELLO")));
        assertEquals(TEXT, text(exported(out, "WORLD")));
    }

    @Test
    public void anUndamagedExportStillSucceeds() throws Exception {
        Path image = imageWithDamagedFileFirst();
        Path out = Files.createDirectory(work.resolve("out"));
        Result result = run("export", "-d", image.toString(), "--raw", "-o", out.toString(), "HELLO", "WORLD");
        assertEquals(0, result.exitCode, result.toString());
        assertNotNull(exported(out, "HELLO"));
        assertNotNull(exported(out, "WORLD"));
    }

    /** A raw ProDOS text file as a string: high bits cleared, returns as newlines. */
    private static String text(Path path) throws Exception {
        byte[] bytes = Files.readAllBytes(path);
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            char c = (char) (b & 0x7f);
            sb.append(c == '\r' ? '\n' : c);
        }
        return sb.toString();
    }

    /** The exported file for a name, whatever extension the export method gave it. */
    private static Path exported(Path dir, String name) throws Exception {
        try (var files = Files.list(dir)) {
            return files.filter(p -> p.getFileName().toString().startsWith(name)).findFirst().orElse(null);
        }
    }

    /** BROKEN, then HELLO and WORLD; BROKEN's second data block points outside the volume. */
    private Path imageWithDamagedFileFirst() throws Exception {
        Path image = work.resolve("prodos.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "140K", "-n", "TEST").exitCode);
        Path text = work.resolve("hello.txt");
        Files.writeString(text, TEXT, StandardCharsets.US_ASCII);
        for (String name : new String[] { "BROKEN", "HELLO", "WORLD" }) {
            assertEquals(0, run("import", "-d", image.toString(), "--text", "--name", name, text.toString()).exitCode);
        }
        Source source = Sources.create(image.toFile()).orElseThrow();
        FormattedDisk disk = Disks.inspect(source).disks.getFirst();
        ProdosFileEntry broken = (ProdosFileEntry) disk.getFiles().stream()
                .filter(f -> "BROKEN".equals(f.getFilename())).findFirst().orElseThrow();
        assertTrue(broken.isSaplingFile());
        BlockDevice device = disk.get(BlockDevice.class).orElseThrow();
        DataBuffer indexBlock = device.readBlock(broken.getKeyPointer());
        indexBlock.putByte(1, 0x34);
        indexBlock.putByte(0x101, 0x12);
        device.writeBlock(broken.getKeyPointer(), indexBlock);
        disk.save();
        return image;
    }

    private record Result(int exitCode, String out, String err) {}

    private static Result run(String... args) {
        StringWriter err = new StringWriter();
        CommandLine cmd = new CommandLine(new Main());
        cmd.setExecutionExceptionHandler(new PrintExceptionMessageHandler());
        cmd.setErr(new PrintWriter(err, true));
        PrintStream originalOut = System.out, originalErr = System.err;
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream(), errBytes = new ByteArrayOutputStream();
        System.setOut(new PrintStream(outBytes, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(errBytes, true, StandardCharsets.UTF_8));
        int exitCode;
        try {
            exitCode = cmd.execute(args);
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
        return new Result(exitCode, outBytes.toString(StandardCharsets.UTF_8),
                err + errBytes.toString(StandardCharsets.UTF_8));
    }
}
