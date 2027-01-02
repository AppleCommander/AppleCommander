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

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.applecommander.acx.Main;
import io.github.applecommander.acx.base.ReusableCommandOptions;
import io.github.applecommander.acx.command.BatchManifest.Entry;
import io.github.applecommander.acx.command.BatchManifest.ManifestException;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;

@Command(name = "batch", description = {
        "Run the acx commands listed in a manifest, one after another in this process.",
        "Text manifest: one command per line (the words after 'acx'), shell-like quoting,",
        "'#' comments, blank lines skipped. JSON manifest: an array of argument arrays.",
        "Stops at the first command that fails unless --keep-going is given.",
        "Exit code: 0 if every command succeeded, 1 if any failed, 2 if the manifest",
        "cannot be read." })
public class BatchCommand extends ReusableCommandOptions {
    /** Exit code when the manifest cannot be read; nothing has run. */
    public static final int MANIFEST_ERROR = 2;

    private static boolean running;

    @Option(names = { "--keep-going" }, description = "Run every command even after one fails.")
    private boolean keepGoing;

    @Option(names = { "--json" }, description = "Write the results as one JSON object. Each command's standard "
            + "output and standard error are captured into it as text instead of being shown.")
    private boolean json;

    @Parameters(index = "0", paramLabel = "<manifest>", description = "Manifest file, or '-' for standard input.")
    private String manifest;

    private enum Status { OK, FAILED, SKIPPED }

    private record Result(Entry entry, Status status, int exitCode, String output, String errors) {}

    @Override
    public int handleCommand() throws Exception {
        if (running) {
            System.err.println("A batch cannot run another batch.");
            return 1;
        }
        List<Entry> entries;
        try {
            entries = BatchManifest.parse(readManifest());
        } catch (ManifestException | IOException e) {
            System.err.printf("Manifest '%s': %s%n", manifest, e.getMessage());
            return MANIFEST_ERROR;
        }

        List<Result> results = new ArrayList<>();
        running = true;
        try {
            boolean stopped = false;
            for (Entry entry : entries) {
                if (stopped) {
                    results.add(new Result(entry, Status.SKIPPED, 0, null, null));
                    continue;
                }
                Result result = runOne(entry);
                results.add(result);
                if (result.status() == Status.FAILED && !keepGoing) {
                    stopped = true;
                }
            }
        } finally {
            running = false;
        }

        int exitCode = results.stream().anyMatch(r -> r.status() == Status.FAILED) ? 1 : 0;
        if (json) {
            printJson(results, exitCode);
        } else {
            printText(results);
        }
        System.out.flush();
        return exitCode;
    }

    private String readManifest() throws IOException {
        byte[] bytes = "-".equals(manifest) ? System.in.readAllBytes() : Files.readAllBytes(Path.of(manifest));
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private Result runOne(Entry entry) {
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        ByteArrayOutputStream capturedOut = new ByteArrayOutputStream();
        ByteArrayOutputStream capturedErr = new ByteArrayOutputStream();
        if (json) {
            System.setOut(new PrintStream(capturedOut, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(capturedErr, true, StandardCharsets.UTF_8));
        }
        LogLevels logLevels = LogLevels.save();
        int exitCode;
        try {
            // A new command line for every entry, so no option value carries over.
            CommandLine cmd = Main.createCommandLine();
            PrintWriter out = new PrintWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8), true);
            PrintWriter err = new PrintWriter(new OutputStreamWriter(System.err, StandardCharsets.UTF_8), true);
            cmd.setOut(out);
            cmd.setErr(err);
            if (json) {
                // Captured text goes into JSON strings: no terminal color codes.
                cmd.setColorScheme(CommandLine.Help.defaultColorScheme(CommandLine.Help.Ansi.OFF));
            }
            try {
                exitCode = cmd.execute(entry.args().toArray(String[]::new));
            } catch (RuntimeException e) {
                err.println(e.getMessage());
                exitCode = 1;
            }
            out.flush();
            err.flush();
            System.out.flush();
            System.err.flush();
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
            logLevels.restore();
        }
        Status status = exitCode == 0 ? Status.OK : Status.FAILED;
        return json
            ? new Result(entry, status, exitCode, capturedOut.toString(StandardCharsets.UTF_8),
                    capturedErr.toString(StandardCharsets.UTF_8))
            : new Result(entry, status, exitCode, null, null);
    }

    private void printText(List<Result> results) {
        System.out.printf("Batch '%s': %d commands; %d succeeded, %d failed, %d skipped.%n", manifest,
                results.size(), count(results, Status.OK), count(results, Status.FAILED), count(results, Status.SKIPPED));
        for (Result result : results) {
            String status = switch (result.status()) {
                case OK -> "ok";
                case FAILED -> "failed (" + result.exitCode() + ")";
                case SKIPPED -> "skipped";
            };
            System.out.printf("  %-6s %-12s %s%n", "#" + result.entry().line(), status,
                    BatchManifest.display(result.entry().args()));
        }
    }

    private void printJson(List<Result> results, int exitCode) {
        JsonObject root = new JsonObject();
        root.addProperty("manifest", manifest);
        root.addProperty("commands", results.size());
        root.addProperty("succeeded", count(results, Status.OK));
        root.addProperty("failed", count(results, Status.FAILED));
        root.addProperty("skipped", count(results, Status.SKIPPED));
        root.addProperty("exitCode", exitCode);
        JsonArray items = new JsonArray();
        for (Result result : results) {
            JsonObject item = new JsonObject();
            item.addProperty("line", result.entry().line());
            JsonArray command = new JsonArray();
            result.entry().args().forEach(command::add);
            item.add("command", command);
            item.addProperty("status", result.status().name().toLowerCase());
            if (result.status() != Status.SKIPPED) {
                item.addProperty("exitCode", result.exitCode());
                item.addProperty("output", result.output());
                item.addProperty("errors", result.errors());
            }
            items.add(item);
        }
        root.add("results", items);
        System.out.println(new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root));
    }

    private static long count(List<Result> results, Status status) {
        return results.stream().filter(r -> r.status() == status).count();
    }

    /** -v and --quiet on one line change the global log level; put it back afterwards. */
    private record LogLevels(Level rootLevel, List<Level> handlerLevels) {
        static LogLevels save() {
            Logger root = LogManager.getLogManager().getLogger("");
            List<Level> levels = new ArrayList<>();
            for (Handler handler : root.getHandlers()) {
                levels.add(handler.getLevel());
            }
            return new LogLevels(root.getLevel(), levels);
        }
        void restore() {
            Logger root = LogManager.getLogManager().getLogger("");
            root.setLevel(rootLevel);
            Handler[] handlers = root.getHandlers();
            for (int i = 0; i < handlers.length && i < handlerLevels.size(); i++) {
                handlers[i].setLevel(handlerLevels.get(i));
            }
        }
    }
}
