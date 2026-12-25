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

import com.webcodepro.applecommander.storage.DiskFileStoreAdapter;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import com.webcodepro.applecommander.util.filestreamer.FileStreamer;
import com.webcodepro.applecommander.util.filestreamer.FileTuple;
import com.webcodepro.applecommander.util.filestreamer.TypeOfFile;
import io.github.applecommander.acx.base.ReadOnlyDiskContextCommandOptions;
import org.applecommander.archive.binaryii.BinaryIIArchiveWriter;
import org.applecommander.archive.shrinkit.ShrinkitArchiveWriter;
import org.applecommander.archive.shrinkit.ShrinkitArchiveWriter.Compression;
import org.applecommander.device.BlockDevice;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

@Command(name = "archive", description = "Create a ShrinkIt (NuFX) archive: "
            + "files from a disk image (.shk, or .bxy wrapped in Binary II), "
            + "or the whole disk image (.sdk); or a plain Binary II file (.bny).")
public class ArchiveCommand extends ReadOnlyDiskContextCommandOptions {
    private static final Logger LOG = Logger.getLogger(ArchiveCommand.class.getName());

    @Spec
    private CommandSpec spec;

    @Option(names = { "-o", "--output" }, description = "Archive to create.", required = true)
    private File outputFile;

    @Option(names = { "-f", "--force" }, description = "Allow an existing archive to be replaced.")
    private boolean overwriteFlag;

    @Option(names = { "--uncompressed" }, description = "Store threads uncompressed (default: LZW/2 when smaller).")
    private boolean uncompressedFlag;

    @ArgGroup(exclusive = true, heading = "%nArchive type (default from the output name; else --shk):%n")
    private ArchiveType archiveType = new ArchiveType();

    @Parameters(arity = "*", description = "File glob(s) to archive (default = '*', every file in every folder); "
            + "FOLDER/* for the files in one folder, FOLDER/** to include its folders. Not used with --sdk.")
    private List<String> globs = Arrays.asList("*");

    private static class ArchiveType {
        @Option(names = { "--shk" }, description = "Archive files (NuFX file archive).")
        private boolean shk;
        @Option(names = { "--bxy" }, description = "Archive files, wrapped in Binary II.")
        private boolean bxy;
        @Option(names = { "--sdk" }, description = "Archive the whole disk image (NuFX disk archive).")
        private boolean sdk;
        @Option(names = { "--bny" }, description = "Archive files in a plain Binary II file (uncompressed; "
                + "files with a resource fork are skipped).")
        private boolean bny;
    }

    @Override
    public int handleCommand() throws Exception {
        if (outputFile.exists() && !overwriteFlag) {
            throw new ParameterException(spec.commandLine(),
                    String.format("File '%s' exists and overwriting not enabled.", outputFile));
        }
        String lowerName = outputFile.getName().toLowerCase(Locale.ROOT);
        boolean noTypeGiven = !archiveType.shk && !archiveType.bxy && !archiveType.sdk && !archiveType.bny;
        if (archiveType.bny || (noTypeGiven && lowerName.endsWith(".bny"))) {
            return writeBinaryII();
        }
        boolean sdk = archiveType.sdk || (!archiveType.shk && !archiveType.bxy && lowerName.endsWith(".sdk"));
        boolean bxy = archiveType.bxy || (!archiveType.shk && !archiveType.sdk && lowerName.endsWith(".bxy"));

        ShrinkitArchiveWriter writer = new ShrinkitArchiveWriter()
                .compression(uncompressedFlag ? Compression.NONE : Compression.LZW2);
        byte[] archive;
        if (sdk) {
            addDiskImage(writer);
            archive = writer.toNuFX();
        } else {
            addFiles(writer);
            if (writer.getRecordCount() == 0) {
                throw new ParameterException(spec.commandLine(), "No files matched; nothing archived.");
            }
            archive = bxy ? writer.toBinaryII(prodosName(outputFile.getName())) : writer.toNuFX();
        }
        Files.write(outputFile.toPath(), archive);
        LOG.info(() -> String.format("Wrote %d record(s), %,d bytes, to '%s'",
                writer.getRecordCount(), archive.length, outputFile));
        return 0;
    }

    private int writeBinaryII() throws IOException {
        BinaryIIArchiveWriter writer = new BinaryIIArchiveWriter();
        int[] skipped = { 0 };
        FileStreamer.forDisks(selectedDisks())
                .includeTypeOfFile(TypeOfFile.FILE)
                .matchGlobs(globs)
                .stream()
                .forEach(tuple -> {
                    var entry = new DiskFileStoreAdapter.DiskFileEntryAdapter(null, null, tuple.fileEntry);
                    try {
                        writer.addFile(ShrinkitArchiveWriter.fromFileEntry(entry, tuple.fullPath()));
                    } catch (IllegalArgumentException ex) {
                        skipped[0]++;
                        System.err.println("Skipped " + tuple.fullPath() + ": " + ex.getMessage());
                    }
                });
        if (writer.getEntryCount() == 0) {
            throw new ParameterException(spec.commandLine(), "No files matched; nothing archived.");
        }
        byte[] archive;
        try {
            archive = writer.toBinaryII();
        } catch (IllegalStateException ex) {
            throw new ParameterException(spec.commandLine(), ex.getMessage());
        }
        Files.write(outputFile.toPath(), archive);
        LOG.info(() -> String.format("Wrote %d entries, %,d bytes, to '%s'",
                writer.getEntryCount(), archive.length, outputFile));
        return skipped[0] == 0 ? 0 : 1;
    }

    private void addFiles(ShrinkitArchiveWriter writer) {
        FileStreamer.forDisks(selectedDisks())
                .includeTypeOfFile(TypeOfFile.FILE)
                .matchGlobs(globs)
                .stream()
                .forEach(tuple -> addFile(writer, tuple));
    }

    private void addFile(ShrinkitArchiveWriter writer, FileTuple tuple) {
        var entry = new DiskFileStoreAdapter.DiskFileEntryAdapter(null, null, tuple.fileEntry);
        LOG.fine(() -> String.format("Adding '%s'", tuple.fullPath()));
        writer.addFile(ShrinkitArchiveWriter.fromFileEntry(entry, tuple.fullPath()));
    }

    private void addDiskImage(ShrinkitArchiveWriter writer) throws IOException {
        BlockDevice device = blockDevice().orElseThrow(() ->
                new ParameterException(spec.commandLine(), "This disk image cannot be read as 512-byte blocks."));
        int blocks = device.getGeometry().blocksOnDevice();
        byte[] data = device.readRange(0, blocks).asBytes();
        FormattedDisk disk = selectedDisks().isEmpty() ? null : selectedDisks().getFirst();
        int fileSysId = switch (disk) {
            case ProdosFormatDisk _ -> ShrinkitArchiveWriter.FILE_SYS_PRODOS;
            case DosFormatDisk _ -> ShrinkitArchiveWriter.FILE_SYS_DOS33;
            case PascalFormatDisk _ -> 4;
            case null, default -> 0;
        };
        String name = disk instanceof ProdosFormatDisk prodos
                ? prodos.getDiskName().replace("/", "")
                : prodosName(outputFile.getName().replaceFirst("\\.[^.]*$", ""));
        writer.addDiskImage(name, fileSysId, data);
    }

    /// Make a host file name into a ProDOS-style name: letters, digits and periods, up to 15.
    static String prodosName(String name) {
        String cleaned = name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9.]", ".");
        if (cleaned.isEmpty() || !Character.isLetter(cleaned.charAt(0))) {
            cleaned = "A" + cleaned;
        }
        return cleaned.length() > 15 ? cleaned.substring(0, 15) : cleaned;
    }
}
