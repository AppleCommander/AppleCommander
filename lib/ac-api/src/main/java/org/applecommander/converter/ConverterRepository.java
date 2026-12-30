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
package org.applecommander.converter;

import org.applecommander.filestore.ContentType;
import org.applecommander.filestore.FileEntry;

import java.util.Optional;

/// The `ConverterRepository` is used to translate `ContentType` to specific types of converters.
public class ConverterRepository {
    /// Identify the appropriate type of `TextConverter` for the given `ContentType`.
    /// Note that the `TextConverter` is unique in that it possibly has a partner `TextWriter`
    /// that supports writing text to a file.
    public static Optional<TextConverter> getTextConverter(ContentType contentType) {
        return switch (contentType) {
            case HIGH_ASCII -> Optional.of(new ASCIIConverter(true));
            case LOW_ASCII -> Optional.of(new ASCIIConverter(false));
            case PASCAL_TEXT -> Optional.of(new PascalTextConverter());
            case ROBOTWAR_SOURCE -> Optional.of(new RobotWarSourceConverter());
            case MERLIN_SOURCE -> Optional.of(new MerlinSourceConverter());
            default -> Optional.empty();
        };
    }

    /// Identify the appropriate type of `TextWriter` for the given `ContentType`.
    /// Note that the `TextWriter` is unique in that it is two-way and is used for reading
    /// _and_ writing text files.
    public static Optional<TextWriter> getTextWriter(ContentType contentType) {
        return switch (contentType) {
            case HIGH_ASCII -> Optional.of(new ASCIIConverter(true));
            case LOW_ASCII -> Optional.of(new ASCIIConverter(false));
            case PASCAL_TEXT -> Optional.of(new PascalTextConverter());
            default -> Optional.empty();
        };
    }

    /// Get the variable file converter.
    public static Optional<ApplesoftVariables> getVariables(FileEntry fileEntry) {
        return switch (fileEntry.getContentType()) {
            case APPLESOFT_VARIABLES -> Optional.of(new ApplesoftVariables(fileEntry));
            default -> Optional.empty();
        };
    }

    /// Get the BASIC file converter.
    public static Optional<BASICConverter> getBASIC(FileEntry fileEntry) {
        return switch(fileEntry.getContentType()) {
            case APPLESOFT -> Optional.of(new ApplesoftConverter(fileEntry));
            case BUSINESS_BASIC -> Optional.of(new BusinessBASICConverter(fileEntry));
            case INTEGER_BASIC -> Optional.of(new IntegerBASICConverter(fileEntry));
            default -> Optional.empty();
        };
    }

    /// Get the word processor file converter.
    public static Optional<WordProcessorConverter> getWordProcessor(FileEntry fileEntry) {
        return switch(fileEntry.getContentType()) {
            case APPLEWORKS_WORD_PROCESSOR -> Optional.of(new AppleWorksWordProcessorConverter(fileEntry));
            case APPLEWORKS_GS_WORD_PROCESSOR -> Optional.of(new AppleWorksGSWordProcessorConverter(fileEntry));
            case TEACH_DOCUMENT -> Optional.of(new TeachConverter(fileEntry));
            case WORDPERFECT_DOCUMENT -> Optional.of(new WordPerfectConverter(fileEntry));
            case GUTENBERG_DOCUMENT -> Optional.of(new GutenbergConverter(fileEntry));
            case MAGIC_WINDOW_FORMATTED_DOCUMENT -> Optional.of(new MagicWindowFormattedDocument(fileEntry));
            default -> Optional.empty();
        };
    }

    /// Get the spreadsheet file converter.
    public static Optional<SpreadsheetConverter> getSpreadsheet(FileEntry fileEntry) {
        return switch(fileEntry.getContentType()) {
            case APPLEWORKS_SPREADSHEET -> Optional.of(new AppleWorksSpreadsheetConverter(fileEntry));
            default -> Optional.empty();
        };
    }

    /// Get the file type notes converter.
    public static Optional<FileTypeDescriptorConverter> getFileTypeDescriptor(FileEntry fileEntry) {
        if (fileEntry.getContentType() == ContentType.FILE_TYPE_DESCRIPTOR) {
            return Optional.of(new FileTypeDescriptorConverter(fileEntry));
        }
        return Optional.empty();
    }

    public static Optional<DatabaseConverter> getDatabase(FileEntry fileEntry) {
        return switch(fileEntry.getContentType()) {
            case APPLEWORKS_DATABASE -> Optional.of(new AppleWorksDatabaseConverter(fileEntry));
            case FILE_TYPE_DESCRIPTOR -> Optional.of(new FileTypeDescriptorConverter(fileEntry));
            // This is a bit special and atypical. The symbol table itself is used for file names; so the FileStore
            // already has figured out if it is present or not. And since the symbol table doubles as a DatabaseConverter,
            // the syntax requires us to look for the DatabaseConverter instead of the NakedOSSymbolTable.
            case NAKEDOS_SYMBOL_TABLE -> fileEntry.getFileStore().get(DatabaseConverter.class);
            default -> Optional.empty();
        };
    }
}
