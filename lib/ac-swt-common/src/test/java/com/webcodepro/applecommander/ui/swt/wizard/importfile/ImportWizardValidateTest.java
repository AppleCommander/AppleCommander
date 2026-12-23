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
package com.webcodepro.applecommander.ui.swt.wizard.importfile;

import com.webcodepro.applecommander.ui.ImportSpecification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The import wizard checks Applesoft files, and only Applesoft files. On DOS 3.3 the Applesoft
 * type is "A"; "B" is binary, which used to get the Applesoft check and reject ordinary files
 * with "File does not appear to be an Applesoft program". See issue #139.
 */
public class ImportWizardValidateTest {
    @TempDir
    Path work;

    @Test
    public void dosBinaryIsImportedAsIs() throws IOException {
        ImportSpecification spec = spec("notes", "THIS IS JUST TEXT, NOT A PROGRAM.\n", "B");

        assertDoesNotThrow(() -> ImportWizard.validateSpecification(spec));
        assertFalse(spec.hasFileData(), "binary data is not converted");
    }

    @Test
    public void dosApplesoftTextIsTokenized() throws IOException {
        ImportSpecification spec = spec("hello.bas", "10 PRINT \"HELLO\"\n20 END\n", "A");

        ImportWizard.validateSpecification(spec);

        assertTrue(spec.hasFileData(), "Applesoft text is tokenized for a DOS \"A\" file");
    }

    @Test
    public void prodosApplesoftTextIsTokenized() throws IOException {
        ImportSpecification spec = spec("hello.bas", "10 PRINT \"HELLO\"\n20 END\n", "BAS");

        ImportWizard.validateSpecification(spec);

        assertTrue(spec.hasFileData(), "Applesoft text is tokenized for a ProDOS \"BAS\" file");
    }

    @Test
    public void textIsImportedAsIs() throws IOException {
        ImportSpecification spec = spec("notes.txt", "THIS IS JUST TEXT, NOT A PROGRAM.\n", "T");

        assertDoesNotThrow(() -> ImportWizard.validateSpecification(spec));
        assertFalse(spec.hasFileData());
    }

    private ImportSpecification spec(String name, String content, String filetype) throws IOException {
        Path file = work.resolve(name);
        Files.writeString(file, content, StandardCharsets.US_ASCII);
        return new ImportSpecification(file.toString(), name.toUpperCase(), filetype);
    }
}
