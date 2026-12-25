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
package org.applecommander.javafx.filestore.view;

import org.applecommander.applesingle.AppleSingle;
import org.applecommander.bastools.api.Configuration;
import org.applecommander.bastools.api.ModernTokenReader;
import org.applecommander.bastools.api.Parser;
import org.applecommander.bastools.api.Visitors;
import org.applecommander.bastools.api.model.Program;
import org.applecommander.bastools.api.model.Token;
import org.applecommander.transfer.ProdosAttributePreservation;
import org.applecommander.transfer.ProdosAttributes;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/// Imports files from the host file system into a disk, one file at a time.
/// This class does no user interface work, so it can run on a background thread.
///
/// - The cancel check is made before each file; a cancel never interrupts a file.
/// - Progress is reported once after each file is imported.
/// - The first file that fails stops the import. Files imported before it stay,
///   and the result names the failing file and its error.
public class FileImporter {
    /// Import settings, read from `Settings` on the JavaFX thread before the work starts.
    public record Options(boolean decodeAppleSingle, boolean tokenizeApplesoft) {}

    /// Called after each file is imported, with the count so far and the total.
    @FunctionalInterface
    public interface Progress {
        void update(int imported, int total, File file);
    }

    /// The outcome of an import. When `error` is set, `failedFile` is the file that failed.
    public record Result(int imported, int total, boolean cancelled, File failedFile, Throwable error) {
        public boolean failed() {
            return error != null;
        }
    }

    private final Options options;

    public FileImporter(Options options) {
        this.options = Objects.requireNonNull(options);
    }

    /// Import each file into `target` in order, checking `isCancelled` before each one.
    public Result importFiles(List<File> files, Consumer<ProdosAttributes> target,
                              BooleanSupplier isCancelled, Progress progress) {
        int total = files.size();
        int imported = 0;
        for (File file : files) {
            if (isCancelled.getAsBoolean()) {
                return new Result(imported, total, true, null, null);
            }
            try {
                target.accept(toProdosAttributes(file));
            } catch (Throwable t) {
                return new Result(imported, total, false, file, t);
            }
            imported++;
            progress.update(imported, total, file);
        }
        return new Result(imported, total, false, null, null);
    }

    /// Convert one host file into ProDOS attributes, including its data (and resource) forks.
    public ProdosAttributes toProdosAttributes(File file) throws IOException {
        if (ProdosAttributePreservation.test(file.toPath())) {
            ProdosAttributePreservation attrs = ProdosAttributePreservation.parse(file.toPath());
            return attrs.toProdosAttributes();
        }
        else if (options.decodeAppleSingle() && AppleSingle.test(file)) {
            AppleSingle appleSingle = AppleSingle.read(file);
            return ProdosAttributes.from(appleSingle);
        }
        byte[] data = Files.readAllBytes(file.toPath());
        ProdosAttributes.Builder builder = ProdosAttributes.builder()
                .BIN(0x0000).name(file.getName())
                .dataFork(data);
        String alternateName = file.getName();
        if (alternateName.lastIndexOf('.') != -1) {
            alternateName = alternateName.substring(0, alternateName.lastIndexOf('.'));
        }
        if (file.getName().endsWith(".bas") && options.tokenizeApplesoft()) {
            Configuration config = Configuration.builder().sourceFile(file).build();
            Queue<Token> tokens = ModernTokenReader.tokenize(file);
            Parser parser = new Parser(tokens);
            Program program = parser.parse();
            data = Visitors.byteVisitor(config).dump(program);
            builder.BAS(config.startAddress).name(alternateName).dataFork(data);
        }
        else if (file.getName().endsWith(".txt")) {
            builder.TXT().name(alternateName);
        }
        return builder.get();
    }
}
