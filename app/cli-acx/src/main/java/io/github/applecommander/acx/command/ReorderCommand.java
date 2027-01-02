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

import com.webcodepro.applecommander.storage.DirectoryEntry;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import io.github.applecommander.acx.base.ReadWriteDiskCommandOptions;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Command(name = "reorder", description = {
            "Move entries to the front of a DOS 3.3 catalog or a ProDOS directory, in the order given.",
            "Other entries keep their order after them; no file data moves.",
            "ProDOS 8 starts the first .SYSTEM file of the main directory." })
public class ReorderCommand extends ReadWriteDiskCommandOptions {
    @Option(names = { "--dir" }, description = "ProDOS directory to reorder (use '/' as divider); default is the main directory or the DOS 3.3 catalog.")
    private Optional<String> directoryName;

    @Parameters(arity = "1..*", description = "Entry names to put first, in order.")
    private List<String> names;

    @Override
    public int handleCommand() throws Exception {
        FormattedDisk disk = selectedDisks().getFirst();
        if (!(disk instanceof ProdosFormatDisk prodos)) {
            if (disk instanceof DosFormatDisk dos && directoryName.isEmpty()) {
                dos.reorderCatalog(names);
                printNames(disk);
                return 0;
            }
            throw new IOException("reorder works on DOS 3.3 and ProDOS disks only.");
        }
        DirectoryEntry directory = disk;
        if (directoryName.isPresent()) {
            for (String dir : directoryName.get().split("/")) {
                if (dir.isBlank()) continue;
                directory = directory.getFiles().stream()
                        .filter(f -> !f.isDeleted() && f.isDirectory() && dir.equalsIgnoreCase(f.getFilename()))
                        .map(DirectoryEntry.class::cast)
                        .findFirst()
                        .orElseThrow(() -> new IOException(String.format("Directory '%s' not found.", dir)));
            }
        }
        prodos.reorderDirectory(directory, names);
        printNames(directory);
        return 0;
    }

    private static void printNames(DirectoryEntry directory) throws Exception {
        for (FileEntry entry : directory.getFiles()) {
            if (!entry.isDeleted()) {
                System.out.println(entry.getFilename().trim());
            }
        }
    }
}
