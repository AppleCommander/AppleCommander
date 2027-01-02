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

import picocli.CommandLine;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.function.IntSupplier;

/**
 * Runs a command with its standard output sent to a file: the global {@code acx --output}.
 * <p>
 * Text is written as UTF-8 without a byte order mark; bytes a command writes directly (such as
 * {@code export} to standard output) pass through unchanged. Standard error is not redirected.
 * The previous {@code System.out} is restored afterwards, so this nests (a batch line with its
 * own {@code --output} inside a batch whose output goes elsewhere).
 */
public final class StandardOutputFile {
    private StandardOutputFile() {}

    /**
     * Open (or create) the file, point {@code System.out} and the command line's own output
     * writer at it, run the command and restore both. Returns the command's exit code, or 1
     * when the file cannot be opened.
     */
    public static int run(Path file, boolean append, CommandLine commandLine, IntSupplier command) {
        OutputStream stream;
        try {
            stream = append
                ? Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
                : Files.newOutputStream(file);
        } catch (IOException e) {
            commandLine.getErr().println(commandLine.getColorScheme().errorText(
                    String.format("Unable to write output file '%s': %s", file, e.getMessage())));
            return 1;
        }

        PrintStream original = System.out;
        PrintWriter originalWriter = commandLine.getOut();
        PrintStream redirected = new PrintStream(new BufferedOutputStream(stream), false, StandardCharsets.UTF_8);
        PrintWriter writer = new PrintWriter(new OutputStreamWriter(redirected, StandardCharsets.UTF_8), true);
        System.setOut(redirected);
        commandLine.setOut(writer);
        int exitCode;
        try {
            exitCode = command.getAsInt();
        } finally {
            writer.flush();
            System.setOut(original);
            commandLine.setOut(originalWriter);
            redirected.close();
        }
        if (redirected.checkError()) {
            commandLine.getErr().println(commandLine.getColorScheme().errorText(
                    String.format("Error writing output file '%s'.", file)));
            return exitCode == 0 ? 1 : exitCode;
        }
        return exitCode;
    }
}
