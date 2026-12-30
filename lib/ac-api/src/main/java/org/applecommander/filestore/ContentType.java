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
package org.applecommander.filestore;

/// ContentType are the types of files that AppleCommander recognizes.
/// The ultimate intent is that there will be filters or viewers for them.
/// Part of the management can be deferred to the `FileMagic` class.
///
/// Each `ContentType` also has a (much more generic) `Subtype` that declares
/// what type of content this is. This is intended to allow a simpler choice
/// for viewers. (Instead of 10+ checks for graphics types, every graphics
/// type will indicate by teh subtype that it is graphics, for instance).
///
/// @see org.applecommander.util.FileMagic
/// @see Subtype
public enum ContentType {
    /// The content type is unknown.
    UNKNOWN(Subtype.NONE),
    /// Disk images types.
    DISK_IMAGE(Subtype.FILE_STORE),
    /// Archive image types.
    ARCHIVE_IMAGE(Subtype.FILE_STORE),
    /// High ASCII text file.
    HIGH_ASCII(Subtype.TEXT),
    /// Low (normal) ASCII. Aka, modern text files.
    LOW_ASCII(Subtype.TEXT),
    /// Pascal TEXT file.
    PASCAL_TEXT(Subtype.TEXT),
    /// Applesoft VAR file.
    APPLESOFT_VARIABLES(Subtype.BASIC_VARIABLES),
    /// Applesoft BASIC tokenized program.
    APPLESOFT(Subtype.BASIC),
    /// Apple /// Business BASIC tokenized program.
    BUSINESS_BASIC(Subtype.BASIC),
    /// 6502/65C02 application.
    BINARY_65C02(Subtype.DISASSEMBLY),
    /// Apple Pascal p-code application.
    PASCAL_CODEFILE(Subtype.SEGMENTED_APPLICATION),
    /// Z80 application.
    BINARY_Z80(Subtype.DISASSEMBLY),
    /// Binary file. Unknown subtype.
    BINARY(Subtype.NONE),
    /// AppleWorks word processor document ($1A AWP).
    APPLEWORKS_WORD_PROCESSOR(Subtype.WORD_PROCESSOR),
    /// AppleWorks GS word processor document ($50/$8010 GWP).
    APPLEWORKS_GS_WORD_PROCESSOR(Subtype.WORD_PROCESSOR),
    /// File Type Descriptor file ($42).
    FILE_TYPE_DESCRIPTOR(Subtype.DATABASE),
    /// Teach Document file ($50/$5445 GWP).
    TEACH_DOCUMENT(Subtype.WORD_PROCESSOR),
    /// WordPerfect word processing file ($A0/$0000 WP).
    WORDPERFECT_DOCUMENT(Subtype.WORD_PROCESSOR),
    /// Gutenberg word processing file.
    GUTENBERG_DOCUMENT(Subtype.WORD_PROCESSOR),
    /// AppleWorks Spreadsheet ($1B ASP).
    APPLEWORKS_SPREADSHEET(Subtype.SPREADSHEET),
    /// AppleWorks Database ($19 ADB).
    APPLEWORKS_DATABASE(Subtype.DATABASE),
    /// NakedOS symbol table (DF03/DF04 FSYMTBL1/FSYMTBL2).
    NAKEDOS_SYMBOL_TABLE(Subtype.DATABASE),
    /// Integer BASIC tokenized program.
    INTEGER_BASIC(Subtype.BASIC),
    /// RobotWar source code. No CR's, just "]" at beginning of line.
    ROBOTWAR_SOURCE(Subtype.TEXT),
    /// MagicWindow "formatted" document (type "B" not "T").
    MAGIC_WINDOW_FORMATTED_DOCUMENT(Subtype.WORD_PROCESSOR),
    /// Merlin source formats.
    MERLIN_SOURCE(Subtype.TEXT);

    public final Subtype subtype;

    private ContentType(Subtype subtype) {
        this.subtype = subtype;
    }

    /// Subtype indicates a broad type of this file with the intent of
    /// identifying the viewer and/or possible interfaces that can be
    /// discovered to translate to a modern format or view.
    public enum Subtype {
        /// We have no details on this particular file.
        NONE,
        /// This file should be viewed as a `FileStore`. Useful for the images that contain other
        /// images (lots of SHK or ZIP files).
        FILE_STORE,
        /// Represents a text format, irrespective of the actual formatting of the text file.
        TEXT,
        /// Represents stored BASIC variables.
        BASIC_VARIABLES,
        /// Represents a generalized BASIC program.
        BASIC,
        /// Represents a binary application that is expected to be able to be disassembled. Note that content type
        /// should be used to determine specific CPU.
        DISASSEMBLY,
        /// Represents an application that has various application segments.
        SEGMENTED_APPLICATION,
        /// Represents a generalized word processor. Goal isn't an _exact_ replica but something really close.
        WORD_PROCESSOR,
        /// Represents a generalized spreadsheet or something that can be displayed as a spreadsheet.
        SPREADSHEET,
        /// Represents a generalized database.
        DATABASE;
    }
}
