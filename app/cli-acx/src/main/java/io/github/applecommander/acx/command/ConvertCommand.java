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

import com.webcodepro.applecommander.storage.DiskFactory;
import com.webcodepro.applecommander.storage.Disks;
import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.Sources;
import io.github.applecommander.acx.base.ReusableCommandOptions;
import org.applecommander.source.Source;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.zip.GZIPOutputStream;

@Command(name = "convert", description = 
            "Uncompress a ShrinkIt or Binary II file; "
            + "or convert a DiskCopy 4.2 image into a ProDOS disk image.")
public class ConvertCommand extends ReusableCommandOptions {
    @Option(names = { "-d", "--disk" }, description = "Image to create [$ACX_DISK_NAME].", required = true,
            defaultValue = "${ACX_DISK_NAME}")
    private String diskName;
    
    @Option(names = { "-f", "--force" }, description = "Allow existing disk image to be replaced.")
    private boolean overwriteFlag;

    @Parameters(description = "Archive to convert.", arity = "1")
    private String archiveName;

    @Override
    public int handleCommand() {
        File targetFile = new File(diskName);
        if (targetFile.exists() && !overwriteFlag) {
            throw new RuntimeException("File exists and overwriting not enabled.");
        }
        File archiveFile = new File(archiveName);
        if (!archiveFile.isFile()) {
            throw new RuntimeException(String.format("Archive '%s' does not exist.", archiveName));
        }

        Source source = Sources.create(archiveFile).orElseThrow(() -> new RuntimeException(
                String.format("Unable to read '%s'.", archiveName)));
        DiskFactory.Context ctx = Disks.inspect(source);
        if (ctx.disks.isEmpty()) {
            throw new RuntimeException(String.format("No disk image was found in '%s'.", archiveName));
        }
        FormattedDisk disk = ctx.disks.getFirst();
        // Write the disk's own data: the plain blocks or sectors, without the archive or image
        // container (ShrinkIt, Binary II, DiskCopy) it came from.
        byte[] data = disk.getSource().readAllBytes().asBytes();
        try (OutputStream output = open(targetFile)) {
            output.write(data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        return 0;
    }

    private static OutputStream open(File file) throws IOException {
        OutputStream output = new FileOutputStream(file);
        if (file.getName().toLowerCase().endsWith(".gz")) {
            output = new GZIPOutputStream(output);
        }
        return output;
    }
}
