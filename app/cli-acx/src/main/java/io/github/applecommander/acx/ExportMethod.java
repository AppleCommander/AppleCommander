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
package io.github.applecommander.acx;

import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.storage.filters.*;
import io.github.applecommander.filters.AppleSingleFileFilter;
import io.github.applecommander.filters.RawFileFilter;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

public enum ExportMethod {
    APPLESINGLE(ignored -> new AppleSingleFileFilter(), "as", "applesingle"),
    APPLESOFT(ignored -> new ApplesoftFileFilter(), "bas", "applesoft"),
    APPLEWORKS_DATABASE(ignored -> new AppleWorksDataBaseFileFilter(), "adb"),
    APPLEWORKS_SPREADSHEET(ignored -> new AppleWorksSpreadSheetFileFilter(), "asp"),
    APPLEWORKS_WORDPROCESSOR(ignored -> new AppleWorksWordProcessorFileFilter(), "awp"),
    APPLEWORKS_GS_WORDPROCESSOR(ignored -> new AppleWorksGSWordProcessorFileFilter(), "awgs", "gwp"),
    APPLEWORKS_GS_RTF(ignored -> new AppleWorksGSRtfFileFilter(), "awgs-rtf", "gwp-rtf"),
    ASSEMBLY_SOURCE(ignored -> new AssemblySourceFileFilter(), "asm", "assembly"),
    BINARY(ignored -> new BinaryFileFilter(), "bin", "binary"),
    BUSINESS_BASIC(ignored -> new BusinessBASICFileFilter(), "bbas", "business-basic"),
    DISASSEMBLY(fileEntry -> new DisassemblyFileFilter(fileEntry), "disasm", "disassembly"),
    GRAPHICS(ignored -> new GraphicsFileFilter(), "gr", "graphics"),
    GUTENBERG_FILE(ignored -> new GutenbergFileFilter(), "gutenberg"),
    HEX_DUMP(ignored -> new HexDumpFileFilter(), "hex"),
    INTEGER_BASIC(ignored -> new IntegerBasicFileFilter(), "int", "integer"),
    PASCAL_TEXT(ignored -> new PascalTextFileFilter(), "ptext", "pascal-text"),
    RAW(ignored -> new RawFileFilter(), "raw"),
    TEACH_RTF(ignored -> new TeachRtfFileFilter(), "teach-rtf"),
    TEACH(ignored -> new TeachFileFilter(), "teach"),
    WORDPERFECT(ignored -> new WordPerfectFileFilter(), "wordperfect", "wp"),
    TEXT(ignored -> new TextFileFilter(), "text");
    
    private final Function<FileEntry,FileFilter> fileFilterFn;
    private final List<String> codes;
    
    ExportMethod(Function<FileEntry, FileFilter> fileFilterFn, String... codes) {
        this.fileFilterFn = fileFilterFn;
        this.codes = Arrays.asList(codes);
    }
    
    public FileFilter create(FileEntry fileEntry) {
        return fileFilterFn.apply(fileEntry);
    }
    public List<String> getCodes() {
        return codes;
    }
}