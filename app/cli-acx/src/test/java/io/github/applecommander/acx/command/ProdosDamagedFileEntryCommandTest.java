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
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.ui.DirectoryLister;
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
 * A ProDOS file whose index block points to a data block outside the volume is listed and
 * reported as damaged by {@code acx ls}, {@code ac -ll} (through DirectoryLister) and
 * {@code acx check}, and {@code acx get} says what is damaged instead of failing with an
 * internal error. (A key block outside the volume in the volume directory keeps the image
 * from being recognized as ProDOS at all; the library tests cover that case.)
 */
public class ProdosDamagedFileEntryCommandTest {
    private static final String DAMAGE = "points to data block 4660, outside the volume (280 blocks)";

    @TempDir
    Path work;

    @Test
    public void listShowsTheDamage() throws Exception {
        Path image = imageWithDamagedFile();
        Result result = run("ls", "-d", image.toString());
        assertEquals(0, result.exitCode, result.toString());
        assertTrue(result.out.contains("HELLO"), result.out);
        assertTrue(result.out.contains("BROKEN"), result.out);
        assertTrue(result.out.contains("[damaged: index block ") && result.out.contains(DAMAGE + "]"), result.out);
    }

    @Test
    public void jsonListHasTheDamage() throws Exception {
        Path image = imageWithDamagedFile();
        Result result = run("ls", "--json", "-d", image.toString());
        assertEquals(0, result.exitCode, result.toString());
        assertTrue(result.out.contains("\"damaged\":\"index block ") && result.out.contains(DAMAGE + "\""), result.out);
        // Only the damaged file has the property.
        assertEquals(1, result.out.split("\"damaged\"", -1).length - 1, result.out);
    }

    @Test
    public void detailedDirectoryListerShowsTheDamage() throws Exception {
        Path image = imageWithDamagedFile();
        String out = captureOut(() -> DirectoryLister.text(FormattedDisk.FILE_DISPLAY_DETAIL).list(image.toString()));
        assertTrue(out.contains("BROKEN"), out);
        assertTrue(out.contains(" [damaged: index block ") && out.contains(DAMAGE + "]"), out);
    }

    @Test
    public void checkReportsTheDamage() throws Exception {
        Path image = imageWithDamagedFile();
        Result result = run("check", "-d", image.toString());
        assertEquals(0, result.exitCode, result.toString());
        assertTrue(result.out.contains("[file      ] File BROKEN in /TEST/ is damaged: index block ") && result.out.contains(DAMAGE + "."), result.out);
    }

    @Test
    public void getSaysWhatIsDamaged() throws Exception {
        Path image = imageWithDamagedFile();
        Result result = run("get", "-d", image.toString(), "BROKEN");
        assertNotEquals(0, result.exitCode, result.toString());
        assertTrue(result.err.contains("File BROKEN is damaged: index block ") && result.err.contains(DAMAGE + "."), result.toString());
    }

    private Path imageWithDamagedFile() throws Exception {
        Path image = work.resolve("prodos.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "140K", "-n", "TEST").exitCode);
        Path text = work.resolve("hello.txt");
        Files.writeString(text, "HELLO, WORLD\n".repeat(100), StandardCharsets.US_ASCII);
        assertEquals(0, run("import", "-d", image.toString(), "--text", "--name", "HELLO", text.toString()).exitCode);
        assertEquals(0, run("import", "-d", image.toString(), "--text", "--name", "BROKEN", text.toString()).exitCode);

        Source source = Sources.create(image.toFile()).orElseThrow();
        FormattedDisk disk = Disks.inspect(source).disks.getFirst();
        FileEntry entry = disk.getFiles().stream()
                .filter(f -> "BROKEN".equals(f.getFilename()))
                .findFirst().orElseThrow();
        // BROKEN is a sapling (1,300 bytes); point its second data block outside the volume.
        ProdosFileEntry prodos = (ProdosFileEntry) entry;
        assertTrue(prodos.isSaplingFile());
        BlockDevice device = disk.get(BlockDevice.class).orElseThrow();
        DataBuffer indexBlock = device.readBlock(prodos.getKeyPointer());
        indexBlock.putByte(1, 0x34);
        indexBlock.putByte(0x101, 0x12);
        device.writeBlock(prodos.getKeyPointer(), indexBlock);
        disk.save();
        return image;
    }

    private record Result(int exitCode, String out, String err) {}

    private static Result run(String... args) {
        StringWriter err = new StringWriter();
        CommandLine cmd = new CommandLine(new Main());
        cmd.setExecutionExceptionHandler(new PrintExceptionMessageHandler());
        cmd.setErr(new PrintWriter(err, true));
        int[] exitCode = new int[1];
        String out = captureOut(() -> exitCode[0] = cmd.execute(args));
        return new Result(exitCode[0], out, err.toString());
    }

    private interface Action {
        void run() throws Exception;
    }

    /** acx and DirectoryLister print to System.out; capture it for one action. */
    private static String captureOut(Action action) {
        PrintStream original = System.out;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        System.setOut(new PrintStream(bytes, true, StandardCharsets.UTF_8));
        try {
            action.run();
        } catch (Exception e) {
            throw new AssertionError(e);
        } finally {
            System.setOut(original);
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }
}
