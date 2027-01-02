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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.applecommander.acx.Main;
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

/** {@code acx ls --json} gives each entry a "values" object with plain numbers, booleans and dates. */
public class ListCommandJsonTest {
    @TempDir
    Path work;

    @Test
    public void prodosEntriesHaveMachineValues() throws IOException {
        Path disk = work.resolve("json.po");
        Path data = work.resolve("data.bin");
        Files.write(data, new byte[20_000]);
        assertEquals(0, run("create", "-d", disk.toString(), "--prodos", "-n", "JSON"));
        assertEquals(0, run("mkdir", "-d", disk.toString(), "SUB"));
        assertEquals(0, run("import", "-d", disk.toString(), "--raw", "--type", "BIN", "--addr", "0x2000",
                "--dir", "SUB", "--name", "BIGFILE", data.toString()));
        assertEquals(0, run("lock", "-d", disk.toString(), "SUB/BIGFILE"));

        JsonObject listing = listJson(disk, "--recursive");

        JsonArray files = listing.getAsJsonArray("disks").get(0).getAsJsonObject().getAsJsonArray("files");
        JsonObject directory = files.get(0).getAsJsonObject();
        JsonObject big = files.get(1).getAsJsonObject();
        assertEquals("20,000", big.get("size").getAsString(), "display columns are unchanged");

        JsonObject values = big.getAsJsonObject("values");
        assertEquals("SUB/BIGFILE", values.get("path").getAsString());
        assertEquals("BIGFILE", values.get("name").getAsString());
        assertEquals("BIN", values.get("type").getAsString());
        assertEquals(20_000, values.get("size").getAsInt());
        assertEquals(0x2000, values.get("auxType").getAsInt());
        assertEquals(0x2000, values.get("address").getAsInt());
        assertEquals(41, values.get("blocks").getAsInt());
        assertTrue(values.get("locked").getAsBoolean());
        assertFalse(values.get("directory").getAsBoolean());
        assertTrue(values.get("modified").getAsString().matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}"),
                values.get("modified").getAsString());

        assertTrue(directory.getAsJsonObject("values").get("directory").getAsBoolean());
        assertFalse(directory.getAsJsonObject("values").has("address"));
    }

    @Test
    public void dosEntriesHaveSectorCount() throws IOException {
        Path disk = work.resolve("json.dsk");
        Path data = work.resolve("data.bin");
        Files.write(data, new byte[1000]);
        assertEquals(0, run("create", "-d", disk.toString(), "--dos"));
        assertEquals(0, run("import", "-d", disk.toString(), "--raw", "--type", "B", "--addr", "0x300",
                "--name", "PROGRAM", data.toString()));

        JsonObject listing = listJson(disk);

        JsonObject values = listing.getAsJsonArray("disks").get(0).getAsJsonObject()
                .getAsJsonArray("files").get(0).getAsJsonObject().getAsJsonObject("values");
        assertEquals("PROGRAM", values.get("name").getAsString());
        assertEquals(0x300, values.get("address").getAsInt());
        assertTrue(values.get("sectors").getAsInt() > 0);
        assertFalse(values.has("auxType"));
    }

    private static JsonObject listJson(Path disk, String... options) {
        PrintStream original = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));
            String[] args = new String[3 + options.length];
            args[0] = "ls";
            args[1] = "-d";
            args[2] = disk.toString();
            System.arraycopy(options, 0, args, 3, options.length);
            String[] full = new String[args.length + 1];
            System.arraycopy(args, 0, full, 0, args.length);
            full[args.length] = "--json";
            assertEquals(0, run(full));
        } finally {
            System.setOut(original);
        }
        return JsonParser.parseString(output.toString(StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }
}
