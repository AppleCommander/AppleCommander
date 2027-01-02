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

import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import io.github.applecommander.acx.base.ReadWriteDiskCommandOptions;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

import java.util.logging.Logger;

@Command(name = "startup", description = {
        "Change the program a DOS 3.3 disk runs when it boots (the name given to INIT).",
        "'acx info' shows the current one." })
public class StartupCommand extends ReadWriteDiskCommandOptions {
    private static final Logger LOG = Logger.getLogger(StartupCommand.class.getName());

    @Parameters(description = "Program name, such as HELLO.")
    private String programName;

    @Override
    public int handleCommand() {
        FormattedDisk formattedDisk = selectedDisks().getFirst();
        if (formattedDisk instanceof DosFormatDisk dos && dos.getStartupProgram().isPresent()) {
            dos.setStartupProgram(programName);
            return 0;
        }
        LOG.warning("The disk must hold DOS 3.3 (a disk that boots DOS).");
        return 1;
    }
}
