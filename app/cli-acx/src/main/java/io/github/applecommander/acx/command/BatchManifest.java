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
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the list of commands for {@code acx batch}.
 * <p>
 * Text form: one command per line, written as the arguments that follow {@code acx}
 * (a leading {@code acx} word is allowed and dropped). Words are separated by spaces or tabs.
 * {@code '...'} quotes text exactly; inside {@code "..."} only {@code \"} and {@code \\} are
 * escapes. A backslash outside quotes is an ordinary character, so Windows paths need no
 * quoting unless they contain spaces. A word starting with {@code #} starts a comment that runs
 * to the end of the line. Blank lines and comment lines are skipped.
 * <p>
 * JSON form (when the first character that is not white space is {@code [}): an array with one
 * item per command, each either an array of argument strings or a string read like a text line.
 */
public final class BatchManifest {
    private BatchManifest() {}

    /** One command: its line number (text form) or position (JSON form, from 1), and its arguments. */
    public record Entry(int line, List<String> args) {}

    /** The manifest cannot be read as a list of commands. */
    public static class ManifestException extends Exception {
        private static final long serialVersionUID = 1L;
        public ManifestException(String message) {
            super(message);
        }
    }

    public static List<Entry> parse(String content) throws ManifestException {
        if (content.startsWith("﻿")) {
            content = content.substring(1);
        }
        if (content.strip().startsWith("[")) {
            return parseJson(content);
        }
        List<Entry> entries = new ArrayList<>();
        String[] lines = content.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            List<String> args = withoutProgramName(split(line, "line " + (i + 1)));
            if (!args.isEmpty()) {
                entries.add(new Entry(i + 1, args));
            }
        }
        return entries;
    }

    private static List<Entry> parseJson(String content) throws ManifestException {
        JsonElement root;
        try {
            root = JsonParser.parseString(content);
        } catch (JsonParseException e) {
            throw new ManifestException("The JSON manifest cannot be read: " + e.getMessage());
        }
        if (!root.isJsonArray()) {
            throw new ManifestException("A JSON manifest must be an array of commands.");
        }
        List<Entry> entries = new ArrayList<>();
        JsonArray items = root.getAsJsonArray();
        for (int i = 0; i < items.size(); i++) {
            String where = "item " + (i + 1);
            JsonElement item = items.get(i);
            List<String> args = new ArrayList<>();
            if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) {
                args.addAll(split(item.getAsString(), where));
            } else if (item.isJsonArray()) {
                for (JsonElement arg : item.getAsJsonArray()) {
                    if (!arg.isJsonPrimitive() || !arg.getAsJsonPrimitive().isString()) {
                        throw new ManifestException(where + ": every argument must be a string.");
                    }
                    args.add(arg.getAsString());
                }
            } else {
                throw new ManifestException(where + ": a command must be an array of strings or a string.");
            }
            args = withoutProgramName(args);
            if (args.isEmpty()) {
                throw new ManifestException(where + ": the command is empty.");
            }
            entries.add(new Entry(i + 1, args));
        }
        return entries;
    }

    private static List<String> withoutProgramName(List<String> args) {
        if (!args.isEmpty() && args.get(0).equals("acx")) {
            return new ArrayList<>(args.subList(1, args.size()));
        }
        return args;
    }

    /** Split one command line into words, following the quoting rules in the class comment. */
    public static List<String> split(String line, String where) throws ManifestException {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean inWord = false;
        int i = 0;
        int n = line.length();
        while (i < n) {
            char c = line.charAt(i);
            if (c == ' ' || c == '\t') {
                if (inWord) {
                    words.add(word.toString());
                    word.setLength(0);
                    inWord = false;
                }
                i++;
            } else if (c == '#' && !inWord) {
                break;
            } else if (c == '\'') {
                int end = line.indexOf('\'', i + 1);
                if (end < 0) {
                    throw new ManifestException(where + ": a single quote is not closed.");
                }
                word.append(line, i + 1, end);
                inWord = true;
                i = end + 1;
            } else if (c == '"') {
                inWord = true;
                i++;
                boolean closed = false;
                while (i < n) {
                    char d = line.charAt(i);
                    if (d == '"') {
                        closed = true;
                        i++;
                        break;
                    }
                    if (d == '\\' && i + 1 < n && (line.charAt(i + 1) == '"' || line.charAt(i + 1) == '\\')) {
                        word.append(line.charAt(i + 1));
                        i += 2;
                    } else {
                        word.append(d);
                        i++;
                    }
                }
                if (!closed) {
                    throw new ManifestException(where + ": a double quote is not closed.");
                }
            } else {
                word.append(c);
                inWord = true;
                i++;
            }
        }
        if (inWord) {
            words.add(word.toString());
        }
        return words;
    }

    /** Show arguments as one line that {@link #split} reads back the same way. */
    public static String display(List<String> args) {
        List<String> shown = new ArrayList<>();
        for (String arg : args) {
            boolean plain = !arg.isEmpty() && arg.chars().noneMatch(ch -> ch == ' ' || ch == '\t'
                    || ch == '\'' || ch == '"') && !arg.startsWith("#");
            if (plain) {
                shown.add(arg);
            } else if (arg.indexOf('\'') < 0) {
                shown.add("'" + arg + "'");
            } else {
                shown.add('"' + arg.replace("\\", "\\\\").replace("\"", "\\\"") + '"');
            }
        }
        return String.join(" ", shown);
    }
}
