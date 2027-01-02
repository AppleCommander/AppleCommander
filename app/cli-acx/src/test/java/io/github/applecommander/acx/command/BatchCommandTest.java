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
import io.github.applecommander.acx.AcxRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** {@code acx batch} runs a manifest of acx commands in one process. */
public class BatchCommandTest {
    @TempDir
    Path work;

    private Path write(String name, String text) throws IOException {
        Path file = work.resolve(name);
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }

    /** Paths in single quotes, with forward slashes, so the manifest reads them back exactly. */
    private String q(Path path) {
        return "'" + path.toString().replace('\\', '/') + "'";
    }

    @Test
    public void runsEveryLineAndSummarizes() throws IOException {
        Path disk = work.resolve("batch disk.po");
        Path text = write("hello.txt", "HELLO FROM BATCH\n");
        Path listing = work.resolve("listing.txt");
        Path manifest = write("build.acx", String.join("\n",
                "# Build a scratch disk",
                "create -d " + q(disk) + " --prodos -n BATCH",
                "",
                "acx import -d " + q(disk) + " --text-high --name HELLO " + q(text) + "   # leading acx is fine",
                "--output " + q(listing) + " ls -d " + q(disk),
                "get -d " + q(disk) + " HELLO",
                ""));

        AcxRun run = AcxRun.of("batch", manifest.toString());

        assertEquals(0, run.exitCode(), run.stdout() + run.stderr());
        assertTrue(Files.readString(listing).contains("HELLO"), "line 5 wrote its own file");
        String out = run.stdout();
        assertTrue(out.contains("HELLO FROM BATCH"), "line 6 printed the file: " + out);
        assertTrue(out.contains("4 commands; 4 succeeded, 0 failed, 0 skipped."), out);
        assertTrue(out.contains("#2     ok"), out);
        assertTrue(out.contains("#6     ok"), out);
        assertFalse(out.contains("acx import"), "summary shows the command without 'acx'");
    }

    @Test
    public void stopsAtFirstFailure() throws IOException {
        Path disk = work.resolve("stop.po");
        Path manifest = write("stop.acx", String.join("\n",
                "create -d " + q(disk) + " --prodos",
                "info -d " + q(work.resolve("missing.po")),
                "mkdir -d " + q(disk) + " NEVER"));

        AcxRun run = AcxRun.of("batch", manifest.toString());

        assertEquals(1, run.exitCode());
        assertTrue(run.stdout().contains("3 commands; 1 succeeded, 1 failed, 1 skipped."), run.stdout());
        assertTrue(run.stdout().contains("#3     skipped"), run.stdout());
        assertFalse(AcxRun.of("ls", "-d", disk.toString()).stdout().contains("NEVER"));
    }

    @Test
    public void keepGoingRunsTheRest() throws IOException {
        Path disk = work.resolve("keep.po");
        Path manifest = write("keep.acx", String.join("\n",
                "create -d " + q(disk) + " --prodos",
                "info -d " + q(work.resolve("missing.po")),
                "mkdir -d " + q(disk) + " LATER"));

        AcxRun run = AcxRun.of("batch", "--keep-going", manifest.toString());

        assertEquals(1, run.exitCode(), "still fails overall");
        assertTrue(run.stdout().contains("3 commands; 2 succeeded, 1 failed, 0 skipped."), run.stdout());
        assertTrue(AcxRun.of("ls", "-d", disk.toString()).stdout().contains("LATER"));
    }

    @Test
    public void jsonSummaryCapturesEachCommand() throws IOException {
        Path disk = work.resolve("json.dsk");
        Path manifest = write("json.acx", String.join("\n",
                "create -d " + q(disk) + " --dos",
                "ls -d " + q(disk),
                "ls --no-such-option",
                "info -d " + q(disk)));

        AcxRun run = AcxRun.of("batch", "--json", manifest.toString());

        assertEquals(1, run.exitCode());
        JsonObject root = JsonParser.parseString(run.stdout()).getAsJsonObject();
        assertEquals(4, root.get("commands").getAsInt());
        assertEquals(2, root.get("succeeded").getAsInt());
        assertEquals(1, root.get("failed").getAsInt());
        assertEquals(1, root.get("skipped").getAsInt());
        assertEquals(1, root.get("exitCode").getAsInt());
        JsonArray results = root.getAsJsonArray("results");
        JsonObject list = results.get(1).getAsJsonObject();
        assertEquals(2, list.get("line").getAsInt());
        assertEquals("ok", list.get("status").getAsString());
        assertEquals("ls", list.getAsJsonArray("command").get(0).getAsString());
        assertTrue(list.get("output").getAsString().contains("DOS 3.3 format"), list.toString());
        JsonObject bad = results.get(2).getAsJsonObject();
        assertEquals("failed", bad.get("status").getAsString());
        assertEquals(2, bad.get("exitCode").getAsInt(), "usage error");
        String errors = bad.get("errors").getAsString();
        assertTrue(errors.contains("Missing required option"), errors);
        assertFalse(errors.contains("["), "no color codes in captured text");
        JsonObject skipped = results.get(3).getAsJsonObject();
        assertEquals("skipped", skipped.get("status").getAsString());
        assertFalse(skipped.has("exitCode"));
    }

    @Test
    public void jsonManifestFromStandardInput() throws IOException {
        Path disk = work.resolve("stdin.po");
        String manifest = "[[\"create\", \"-d\", " + jsonString(disk) + ", \"--prodos\", \"-n\", \"STDIN\"],"
                + " [\"info\", \"-d\", " + jsonString(disk) + "]]";

        AcxRun run = AcxRun.withInput(manifest.getBytes(StandardCharsets.UTF_8), "batch", "-");

        assertEquals(0, run.exitCode(), run.stdout() + run.stderr());
        assertTrue(run.stdout().contains("STDIN"), run.stdout());
        assertTrue(run.stdout().contains("2 commands; 2 succeeded"), run.stdout());
    }

    @Test
    public void wholeBatchOutputToFile() throws IOException {
        Path disk = work.resolve("whole.po");
        Path log = work.resolve("batch.log");
        Path manifest = write("whole.acx", "create -d " + q(disk) + " --prodos -n WHOLE\nls -d " + q(disk) + "\n");

        AcxRun run = AcxRun.of("--output", log.toString(), "batch", manifest.toString());

        assertEquals(0, run.exitCode());
        assertEquals("", run.stdout());
        String text = Files.readString(log);
        assertTrue(text.contains("WHOLE") && text.contains("2 commands; 2 succeeded"), text);
    }

    @Test
    public void manifestErrorRunsNothing() throws IOException {
        Path disk = work.resolve("never.po");
        Path manifest = write("broken.acx", "create -d " + q(disk) + " --prodos\nls -d 'unclosed\n");

        AcxRun run = AcxRun.of("batch", manifest.toString());

        assertEquals(BatchCommand.MANIFEST_ERROR, run.exitCode());
        assertTrue(run.stderr().contains("line 2: a single quote is not closed."), run.stderr());
        assertFalse(Files.exists(disk));
        assertEquals(BatchCommand.MANIFEST_ERROR, AcxRun.of("batch", work.resolve("none.acx").toString()).exitCode());
    }

    @Test
    public void batchInsideBatchFails() throws IOException {
        Path inner = write("inner.acx", "help\n");
        Path outer = write("outer.acx", "batch " + q(inner) + "\n");

        AcxRun run = AcxRun.of("batch", outer.toString());

        assertEquals(1, run.exitCode());
        assertTrue(run.stderr().contains("A batch cannot run another batch."), run.stderr());
    }

    @Test
    public void verboseOnOneLineDoesNotLeak() throws IOException {
        java.util.logging.Logger root = java.util.logging.LogManager.getLogManager().getLogger("");
        java.util.logging.Level before = root.getLevel();
        Path manifest = write("verbose.acx", "-vvv help\n");

        assertEquals(0, AcxRun.of("batch", manifest.toString()).exitCode());

        assertEquals(before, root.getLevel());
    }

    private static String jsonString(Path path) {
        return "\"" + path.toString().replace("\\", "\\\\") + "\"";
    }
}
