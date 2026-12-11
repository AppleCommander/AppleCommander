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

import io.github.applecommander.acx.base.ReusableCommandOptions;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.FileTypeDescriptorConverter.FileTypeDescriptor;
import org.applecommander.filestore.*;
import org.applecommander.filestore.FileStore;
import org.applecommander.source.Source;
import org.applecommander.source.Sources;
import org.applecommander.util.FileExtensions;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Command(name = "ftd", description = { "Collate all FTD information.", "", """
            Search the given directory for filestores, locate any and all FTD ($42) files
            and gather everything into a single report.  Any exact duplicates will be
            suppressed.
            
            Flag bits:
              15 - Any aux type (must match file type)
              14 - Any file type (must match aux type)
              13 - Beginning of range (see bit 12)
              12 - End of range (see bit 13)
              11..0 - reserved
            """ })
public class FileTypeDescriptorCommand extends ReusableCommandOptions {
    @Parameters(arity = "*", description = "Directories to scan.", paramLabel = "DIRECTORY")
    private List<Path> directories;

    @Option(names = "--quiet", description = "Suppress error messages.")
    private boolean suppressErrorMessages;

    @Option(names = "--show-images", description = "Show image names that have descriptor files.")
    private boolean showImagesWithDescriptorFiles;

    @Option(names = "--ignore", description = "Skip these images if the filename contains this text (case-insensitive).", split = ",")
    private List<String> ignoreFiles;

    @Override
    public int handleCommand() throws Exception {
        if (directories != null) {
            FileVisitor visitor = new FileVisitor(suppressErrorMessages, showImagesWithDescriptorFiles, ignoreFiles);
            for (Path path : directories) {
                if (path.toFile().isDirectory()) {
                    Files.walkFileTree(path, visitor);
                }
                else {
                    visitor.visitFile(path, null);
                }
            }
            if (visitor.fileTypeDescriptors.isEmpty()) {
                System.out.println("No FTD found.");
            }

            System.out.println("Type  Aux.   Flags  Description");
            System.out.println("----  -----  -----  ----------------------------------");
            visitor.fileTypeDescriptors.sort(FileTypeDescriptor.COMPARATOR);
            for (FileTypeDescriptor descriptor : visitor.fileTypeDescriptors) {
                System.out.printf(" $%02X  $%04X  $%04X  %s\n", descriptor.fileType(), descriptor.auxType(),
                        descriptor.flags(), descriptor.description());
            }
            System.out.printf("\nFound %d descriptors; %d were unique.\n", visitor.totalDescriptorsFound,
                    visitor.fileTypeDescriptors.size());
            return 0;
        }
        else {
            System.err.println("Please specify at least one directory.");
            return 1;
        }
    }

    public static class FileVisitor extends SimpleFileVisitor<Path> {
        private static final PathMatcher globMatcher;
        static {
            // Build "glob:**.{do,po,dsk,...}"
            StringBuilder globs = new StringBuilder("glob:**.{");
            boolean first = true;
            for (String ext : FileExtensions.ALL_IMAGE_EXTENSIONS) {
                if (!first) globs.append(",");
                ext = ext.substring(1); // skip the "." - lots of assumptions here!
                // Unix is case-sensitive, so we need to make the pattern case-insensitive (yuck)
                for (char ch : ext.toCharArray()) {
                    globs.append("[");
                    globs.append(Character.toLowerCase(ch));
                    globs.append(Character.toUpperCase(ch));
                    globs.append("]");
                }
                first = false;
            }
            globs.append("}");

            FileSystem fs = FileSystems.getDefault();
            globMatcher = fs.getPathMatcher(globs.toString());
        }

        private final boolean suppressErrorMessages;
        private final boolean showImagesWithDescriptorFiles;
        private final List<FileTypeDescriptor> fileTypeDescriptors = new ArrayList<>();
        private final List<String> imageNamesWithFileTypeDescriptors = new ArrayList<>();
        private final List<String> ignoreFiles = new  ArrayList<>();
        private int totalDescriptorsFound = 0;

        public FileVisitor(boolean suppressErrorMessages, boolean showImagesWithDescriptorFiles, List<String> ignoreFiles) {
            this.suppressErrorMessages = suppressErrorMessages;
            this.showImagesWithDescriptorFiles = showImagesWithDescriptorFiles;
            if (ignoreFiles != null) {
                this.ignoreFiles.addAll(ignoreFiles);
            }
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
            if (globMatcher.matches(file)) {
                String imageName = file.toString();
                for (String ignore : ignoreFiles) {
                    if (imageName.toLowerCase().contains(ignore.toLowerCase())) {
                        return FileVisitResult.CONTINUE;
                    }
                }
                try {
                    Source source = Sources.create(imageName).orElseThrow();
                    FileStoreFactory.Context ctx = FileStores.inspect(source);
                    for (FileStore fileStore : ctx.fileStores) {
                        searchAllFiles(fileStore.getRootDirectory());
                    }
                } catch (Throwable t) {
                    if (!suppressErrorMessages) {
                        System.err.printf("Disk: %s\n", file);
                        System.err.printf("Error: %s\n", t.getMessage());
                    }
                }
            }
            return FileVisitResult.CONTINUE;
        }

        public void searchAllFiles(Directory directory) {
            for (FileEntry file : directory.getFiles()) {
                if (file.isDeleted()) continue;
                Optional<Directory> subdirectory = file.get(Directory.class);
                subdirectory.ifPresent(this::searchAllFiles);
                ConverterRepository.getFileTypeDescriptor(file).ifPresent(converter -> {
                    directory.getFileStore().get(Source.class).ifPresent(source -> {
                        if (showImagesWithDescriptorFiles && !imageNamesWithFileTypeDescriptors.contains(source.getName())) {
                            System.out.printf("Found in: %s\n", source.getName());
                            imageNamesWithFileTypeDescriptors.add(source.getName());
                        }
                    });
                    for (FileTypeDescriptor descriptor : converter.getFileTypeDescriptors()) {
                        totalDescriptorsFound++;
                        if (!fileTypeDescriptors.contains(descriptor)) {
                            fileTypeDescriptors.add(descriptor);
                        }
                    }
                });
            }
        }
    }
}
