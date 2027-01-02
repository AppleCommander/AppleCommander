/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2019-2022 by Robert Greene and others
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

import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.filters.AppleWorksGSGraphicsFileFilter;
import com.webcodepro.applecommander.storage.filters.AppleWorksGSPageLayoutFileFilter;
import com.webcodepro.applecommander.storage.filters.BinaryFileFilter;
import com.webcodepro.applecommander.storage.filters.IigsFontFileFilter;
import com.webcodepro.applecommander.storage.filters.IigsFontLibrary;
import com.webcodepro.applecommander.storage.filters.IigsSoundFileFilter;
import com.webcodepro.applecommander.storage.filters.HexDumpFileFilter;
import com.webcodepro.applecommander.util.filestreamer.FileStreamer;
import com.webcodepro.applecommander.util.filestreamer.FileTuple;
import com.webcodepro.applecommander.util.filestreamer.TypeOfFile;
import io.github.applecommander.acx.ExportMethod;
import io.github.applecommander.acx.base.ReadOnlyDiskImageCommandOptions;
import io.github.applecommander.acx.converter.DiskConverter;
import io.github.applecommander.acx.converter.ExportMethodConverter;
import io.github.applecommander.acx.converter.ExportMethodConverter.ExportMethodCandidates;
import picocli.CommandLine.*;
import picocli.CommandLine.Model.CommandSpec;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Stream;

@Command(name = "export", description = "Export file(s) from a disk image.",
        aliases = { "x", "get" })
public class ExportCommand extends ReadOnlyDiskImageCommandOptions {
    private static Logger LOG = Logger.getLogger(ExportCommand.class.getName());

    @Spec
    private CommandSpec spec;
    
    @ArgGroup(exclusive = true, heading = "%nFile extract methods:%n")
    private FileExtractMethods extraction = new FileExtractMethods();
    
    @Option(names = { "--deleted" }, description = "Include deleted files (use at your own risk!)")
    private boolean deletedFlag;
    
    @Option(names = { "-o", "--output" }, description = "Extract to file or to directory (default is stdout).")
    private File outputFile;
    
    @Option(names = { "--sample-rate" }, paramLabel = "<hertz>",
            description = "Sample rate for IIgs sounds with no rate of their own (default "
                + IigsSoundFileFilter.DEFAULT_SAMPLE_RATE + ").")
    private Integer sampleRate;

    @Option(names = { "--fonts" }, paramLabel = "<disk|folder|file>",
            description = "IIgs fonts to draw AppleWorks GS graphics and page layout picture text with:"
                + " a disk image (its $C8 font files),"
                + " a host folder of font files, or one font file. May be repeated.")
    private List<Path> fontSources;

    @Parameters(arity = "*", description = "File glob(s) to extract (default = '*') - be cautious of quoting!")
    private List<String> globs = Arrays.asList("*");

    public void validate() {
        List<String> errors = new ArrayList<>();
        // multiple files require --output
        if (isMultipleFiles()) {
            if (outputFile == null) {
                errors.add("--output directory must be specified with multiple files");
            } else if (!outputFile.isDirectory()) {
                errors.add("--output must be a directory");
            }
        }
        if (sampleRate != null && (sampleRate < IigsSoundFileFilter.MINIMUM_SAMPLE_RATE
                || sampleRate > IigsSoundFileFilter.MAXIMUM_SAMPLE_RATE)) {
            errors.add(String.format("--sample-rate must be from %d to %d",
                    IigsSoundFileFilter.MINIMUM_SAMPLE_RATE, IigsSoundFileFilter.MAXIMUM_SAMPLE_RATE));
        }
        if (fontSources != null) {
            for (Path path : fontSources) {
                if (!Files.exists(path)) {
                    errors.add(String.format("--fonts '%s' not found", path));
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new ParameterException(spec.commandLine(), String.join(", ", errors));
        }
    }
    
    @Override
    public int handleCommand() throws Exception {
        validate();
        if (sampleRate != null) {
            // The rate applies to every IIgs sound filter chosen, suggested or by method.
            Function<FileEntry,FileFilter> chosen = extraction.extractFunction;
            extraction.extractFunction = entry -> {
                FileFilter ff = chosen.apply(entry);
                if (ff instanceof IigsSoundFileFilter sound) {
                    sound.setSampleRate(sampleRate);
                }
                return ff;
            };
        }
        if (fontSources != null) {
            // The fonts apply to every AppleWorks GS graphics and page layout filter chosen,
            // suggested or by method (a page layout uses them only when drawn as a picture).
            IigsFontLibrary fonts = loadFonts(fontSources);
            Function<FileEntry,FileFilter> chosen = extraction.extractFunction;
            extraction.extractFunction = entry -> {
                FileFilter ff = chosen.apply(entry);
                if (ff instanceof AppleWorksGSGraphicsFileFilter graphics) {
                    graphics.setFonts(fonts);
                } else if (ff instanceof AppleWorksGSPageLayoutFileFilter layout) {
                    layout.setFonts(fonts);
                }
                return ff;
            };
        }
        
        Consumer<FileTuple> fileHandler = 
                (outputFile == null) ? this::writeToStdout : this::writeToOutput;
        
        FileStreamer.forDisks(selectedDisks())
                    .ignoreErrors(true)
                    .includeDeleted(deletedFlag)
                    .includeTypeOfFile(TypeOfFile.FILE)
                    .matchGlobs(globs)
                    .stream()
                    .forEach(fileHandler);
                    
        return 0;
    }
    
    /**
     * Reads the fonts: every $C8 font file on a disk image, every font file in a host folder
     * (and its subfolders), or one host font file. Files that are not fonts are skipped.
     */
    static IigsFontLibrary loadFonts(List<Path> sources) throws IOException {
        IigsFontLibrary fonts = new IigsFontLibrary();
        for (Path path : sources) {
            int before = fonts.size();
            if (Files.isDirectory(path)) {
                try (Stream<Path> files = Files.walk(path, 8)) {
                    for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                        addFontFile(fonts, file);
                    }
                }
            } else if (!addFontFile(fonts, path)) {
                List<FormattedDisk> disks;
                try {
                    disks = new DiskConverter().convert(path.toString());
                } catch (RuntimeException e) {
                    disks = List.of();
                }
                disks.forEach(fonts::addAll);
            }
            int added = fonts.size() - before;
            if (added == 0) {
                LOG.warning(String.format("No IIgs fonts found in '%s'", path));
            } else {
                LOG.info(String.format("%d IIgs fonts read from '%s'", added, path));
            }
        }
        return fonts;
    }

    private static boolean addFontFile(IigsFontLibrary fonts, Path file) throws IOException {
        return Files.size(file) <= IigsFontFileFilter.MAXIMUM_SIZE && fonts.add(Files.readAllBytes(file));
    }

    public boolean hasFiles() {
        return globs != null && globs.size() > 1;
    }
    public boolean isAllFiles() {
        return globs == null || globs.isEmpty();
    }
    public boolean isMultipleFiles() {
        return hasFiles() || isAllFiles();
    }

    public void writeToStdout(FileTuple tuple) {
        try {
            FileFilter ff = extraction.extractFunction.apply(tuple.fileEntry);
            System.out.write(ff.filter(tuple.fileEntry));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
    public void writeToOutput(FileTuple tuple) {
        File file = outputFile;
        FileFilter ff = extraction.extractFunction.apply(tuple.fileEntry);
        if (file.isDirectory()) {
            if (!tuple.paths.isEmpty()) {
                file = new File(outputFile, String.join(File.pathSeparator, tuple.paths));
                boolean created = file.mkdirs();
                if (created) LOG.info(String.format("Directory created: %s", file.getPath()));
            }
            file = new File(file, ff.getSuggestedFileName(tuple.fileEntry));
        }
        LOG.info(String.format("Writing to '%s'", file.getPath()));
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(ff.filter(tuple.fileEntry));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static class FileExtractMethods {
        private Function<FileEntry,FileFilter> extractFunction = this::asSuggestedFile; 

        @Option(names = { "--method" }, converter = ExportMethodConverter.class,
                completionCandidates = ExportMethodCandidates.class,
                description = "Select a specific export method type (${COMPLETION-CANDIDATES}).")
        public void selectExportMethod(final ExportMethod exportMethod) {
            this.extractFunction = exportMethod::create;
        }

        // Short-cuts to some of the more common, non-suggested, filters
        @Option(names = { "--raw", "--binary" }, description = "Extract file in native format.")
        public void setBinaryExtraction(boolean flag) {
            selectExportMethod(ExportMethod.BINARY);
        }
        @Option(names = { "--hex", "--dump" }, description = "Extract file in hex dump format.")
        public void setHexDumpExtraction(boolean flag) {
            selectExportMethod(ExportMethod.HEX_DUMP);
        }
        @Option(names = { "--suggested" }, description = "Extract file as suggested by AppleCommander (default)")
        public void setSuggestedExtraction(boolean flag) {
            this.extractFunction = this::asSuggestedFile;
        }
		@Option(names = { "--as", "--applesingle" }, description = "Extract file to AppleSingle file.")
		public void setAppleSingleExtraction(boolean flag) {
		    selectExportMethod(ExportMethod.APPLESINGLE);
		}
		@Option(names = { "--disassemble", "--assembly", "--disassembly" }, description = "Disassemble file.")
		public void setDisassemblyExtraction(boolean flag) {
		    selectExportMethod(ExportMethod.DISASSEMBLY);
		}
        
        public FileFilter asSuggestedFile(FileEntry entry) {
            FileFilter ff = entry.getSuggestedFilter();
            if (ff instanceof BinaryFileFilter) {
                ff = new HexDumpFileFilter();
            }
            return ff;
        }
    }
}
