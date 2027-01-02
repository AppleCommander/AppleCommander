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
package org.applecommander.javafx.settings;

import org.applecommander.applesingle.AppleSingle;
import org.applecommander.filestore.FileEntry;
import org.applecommander.transfer.ProdosAttributes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;

public enum ExportOption {
    RAW_BINARY("Raw Binary (filename)", ExportOption::copyToRawBinary),
    APPLE_SINGLE("AppleSingle (filename.as)", ExportOption::copyToAppleSingle),
    ATTRIBUTE_PRESERVATION("ProDOS Attribute Preservation (filename#TTAAAA.ext)", ExportOption::copyWithAttributePreservation);

    private final String description;
    private final BiFunction<Path,FileEntry,List<Path>> copyFn;

    ExportOption(String description, BiFunction<Path,FileEntry,List<Path>> copyFn) {
        Objects.requireNonNull(description, "description cannot be null");
        Objects.requireNonNull(copyFn, "copyFn cannot be null");
        this.description = description;
        this.copyFn = copyFn;
    }

    public String getDescription() {
        return description;
    }

    public List<Path> copyToPath(Path directory, FileEntry fileEntry) {
        return copyFn.apply(directory, fileEntry);
    }

    public static Path addToFilename(Path path, String suffix) {
        String name = path.getFileName().toString();
        int idx = name.lastIndexOf('.');
        if (idx == -1) {
            return path.resolveSibling(name.concat(suffix));
        }
        name = name.substring(0, idx).concat(suffix).concat(name.substring(idx));
        return path.resolveSibling(name);
    }

    public static List<Path> copyToRawBinary(Path directory, FileEntry fileEntry) {
        try {
            List<Path> paths = new ArrayList<>();
            Path destination = directory.resolve(fileEntry.getName());
            paths.add(destination);
            Files.write(destination, fileEntry.getDataFork().asBytes(),
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            if (fileEntry.getResourceFork().isPresent()) {
                destination = addToFilename(destination, "-rsrc");
                Files.write(destination, fileEntry.getResourceFork().get().asBytes(),
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                paths.add(destination);
            }
            return paths;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public static AppleSingle createAppleSingle(FileEntry fileEntry) {
        ProdosAttributes attributes = fileEntry.getProdosAttributes();
        AppleSingle.Builder builder = AppleSingle.builder()
                .realName(attributes.name())
                .access(attributes.access())
                .auxType(attributes.auxType())
                .fileType(attributes.fileType())
                .dataFork(fileEntry.getDataFork().asBytes());
        fileEntry.getResourceFork().ifPresent(resourceFork -> builder.resourceFork(resourceFork.asBytes()));
        if (attributes.creation() != null) {
            builder.creationDate(attributes.creation().toInstant());
        }
        if (attributes.modified() != null) {
            builder.modificationDate(attributes.modified().toInstant());
        }
        return builder.build();
    }

    public static List<Path> copyToAppleSingle(Path directory, FileEntry fileEntry) {
        try {
            List<Path> paths = new ArrayList<>();
            Path destination = directory.resolve(fileEntry.getName() + ".as");
            paths.add(destination);
            createAppleSingle(fileEntry).save(destination);
            return paths;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public static List<Path> copyWithAttributePreservation(Path directory, FileEntry fileEntry) {
        try {
            List<Path> paths = new ArrayList<>();
            ProdosAttributes attributes = fileEntry.getProdosAttributes();
            String name = fileEntry.getName();
            String ext = attributes.fileTypeText().toLowerCase();
            int idx = name.lastIndexOf('.');
            if (idx > -1) {
                ext = name.substring(idx + 1).toLowerCase();
                name = name.substring(0, idx);
            }
            Path dataForkPath = directory.resolve(String.format("%s#%02x%04x.%s", name, attributes.fileType(),
                    attributes.auxType(), ext));
            Files.write(dataForkPath, fileEntry.getDataFork().asBytes(),
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            paths.add(dataForkPath);
            if (fileEntry.getResourceFork().isPresent()) {
                Path resourceForkPath = directory.resolve(String.format("%s#%02x%04xr.%s", name, attributes.fileType(),
                        attributes.auxType(), ext));
                Files.write(resourceForkPath, fileEntry.getResourceFork().get().asBytes(),
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                paths.add(resourceForkPath);
            }
            return paths;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
