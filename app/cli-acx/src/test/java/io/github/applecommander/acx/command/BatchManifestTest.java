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

import io.github.applecommander.acx.command.BatchManifest.Entry;
import io.github.applecommander.acx.command.BatchManifest.ManifestException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class BatchManifestTest {
    @Test
    public void splitsWordsWithQuotes() throws ManifestException {
        assertEquals(List.of("import", "-d", "my disk.po", "--name=HELLO WORLD", "C:\\disks\\a.txt", ""),
                BatchManifest.split("import  -d 'my disk.po'\t--name=\"HELLO WORLD\" C:\\disks\\a.txt \"\"", "line 1"));
    }

    @Test
    public void doubleQuoteEscapes() throws ManifestException {
        assertEquals(List.of("say \"hi\"", "C:\\out\\", "C:\\x"),
                BatchManifest.split("\"say \\\"hi\\\"\" \"C:\\out\\\\\" \"C:\\x\"", "line 1"));
    }

    @Test
    public void commentsStartAWord() throws ManifestException {
        assertEquals(List.of("ls", "--globs", "A#B"), BatchManifest.split("ls --globs A#B  # list them", "line 1"));
        assertEquals(List.of("ls", "#1"), BatchManifest.split("ls '#1'", "line 1"));
        assertEquals(List.of(), BatchManifest.split("   # only a comment", "line 1"));
    }

    @Test
    public void unclosedQuoteNamesTheLine() {
        ManifestException e = assertThrows(ManifestException.class,
                () -> BatchManifest.parse("ls -d a.po\n\ninfo -d 'b.po\n"));
        assertTrue(e.getMessage().startsWith("line 3:"), e.getMessage());
    }

    @Test
    public void textManifestSkipsBlankAndCommentLinesAndLeadingAcx() throws ManifestException {
        List<Entry> entries = BatchManifest.parse("\uFEFF# build\r\n\r\nacx create -d a.po --prodos\r\n  ls -d a.po\r\n");
        assertEquals(List.of(new Entry(3, List.of("create", "-d", "a.po", "--prodos")),
                new Entry(4, List.of("ls", "-d", "a.po"))), entries);
    }

    @Test
    public void jsonManifestTakesArraysAndStrings() throws ManifestException {
        List<Entry> entries = BatchManifest.parse("""
                [
                  ["create", "-d", "my disk.po", "--prodos"],
                  "ls -d 'my disk.po'"
                ]
                """);
        assertEquals(List.of(new Entry(1, List.of("create", "-d", "my disk.po", "--prodos")),
                new Entry(2, List.of("ls", "-d", "my disk.po"))), entries);
    }

    @Test
    public void jsonManifestRejectsOtherShapes() {
        assertThrows(ManifestException.class, () -> BatchManifest.parse("[[\"ls\", 1]]"));
        assertThrows(ManifestException.class, () -> BatchManifest.parse("[[]]"));
        assertThrows(ManifestException.class, () -> BatchManifest.parse("[{\"args\": []}]"));
        assertThrows(ManifestException.class, () -> BatchManifest.parse("[\"ls\""));
    }

    @Test
    public void displayReadsBackTheSame() throws ManifestException {
        List<String> args = List.of("import", "my disk.po", "it's", "say \"hi\"", "", "#1", "C:\\a b\\");
        assertEquals(args, BatchManifest.split(BatchManifest.display(args), "display"));
    }
}
