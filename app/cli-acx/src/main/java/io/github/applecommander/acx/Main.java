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

import io.github.applecommander.acx.command.*;
import io.github.applecommander.acx.command.AbstractProofCommand.HiddenProofCommand;
import io.github.applecommander.acx.command.AbstractProofCommand.ProofCommand;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.HelpCommand;
import picocli.CommandLine.Option;

import java.util.logging.ConsoleHandler;
import java.util.logging.ErrorManager;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Primary entry point into the 'acx' utility. 
 */
@Command(name = "acx", mixinStandardHelpOptions = true, versionProvider = VersionProvider.class,
    descriptionHeading = "%n",
    commandListHeading = "%nCommands:%n",
    optionListHeading = "%nOptions:%n",
    description = "'acx' experimental utility", 
    subcommands = {
            CheckCommand.class,
            CompareCommand.class,
            ConvertCommand.class,
            CopyFileCommand.class,
    		CreateDiskCommand.class,
    		DeleteCommand.class,
    		DiskMapCommand.class,
    		DumpCommand.class,
            ExportCommand.class,
            FileTypeDescriptorCommand.class,
            FindDuplicateFilesCommand.class,
            HelpCommand.class,
            ImportCommand.class,
            InfoCommand.class,
            ListCommand.class,
            LockCommand.class,
            MkdirCommand.class,
            OptimizeCommand.class,
            ProofCommand.class,
            ReadCommand.class,
            RenameFileCommand.class,
            RenameDiskCommand.class,
            RmdirCommand.class,
            ScanCommand.class,
            SearchCommand.class,
            UnlockCommand.class,
            WriteCommand.class
    })
public class Main {
    private static final Logger LOG = Logger.getLogger(Main.class.getName());
    private static final Level[] LOG_LEVELS = { Level.OFF, Level.SEVERE, Level.WARNING, Level.INFO,
            Level.CONFIG, Level.FINE, Level.FINER, Level.FINEST };
    
    static {
    	System.setProperty("java.util.logging.SimpleFormatter.format", "%4$s: %5$s%n");
    	useCurrentSystemErr();
    	setAllLogLevels(Level.WARNING);
    }
    /**
     * The JDK's ConsoleHandler keeps the System.err it found when it was created. Replace it
     * with a handler that writes to System.err as it is when a message is logged, so warnings
     * follow the rest of the error output when a caller redirects System.err (as the
     * command-line tests do when they run acx inside their own JVM).
     */
    private static void useCurrentSystemErr() {
        Logger rootLogger = LogManager.getLogManager().getLogger("");
        for (Handler handler : rootLogger.getHandlers()) {
            if (handler instanceof ConsoleHandler) {
                rootLogger.removeHandler(handler);
                rootLogger.addHandler(new SystemErrHandler());
            }
        }
    }
    /** Writes formatted log records to whatever System.err is at the time. */
    static class SystemErrHandler extends Handler {
        SystemErrHandler() {
            setFormatter(new SimpleFormatter());
        }
        @Override
        public void publish(LogRecord logRecord) {
            if (!isLoggable(logRecord)) {
                return;
            }
            String message;
            try {
                message = getFormatter().format(logRecord);
            } catch (Exception e) {
                reportError(null, e, ErrorManager.FORMAT_FAILURE);
                return;
            }
            System.err.print(message);
            System.err.flush();
        }
        @Override
        public void flush() {
            System.err.flush();
        }
        @Override
        public void close() {
            flush();
        }
    }
    private static void setAllLogLevels(Level level) {
    	Logger rootLogger = LogManager.getLogManager().getLogger("");
		rootLogger.setLevel(level);
		for (Handler handler : rootLogger.getHandlers()) {
		    handler.setLevel(level);
		}
    }
    
    // This flag is read in PrintExceptionMessageHandler.
    @Option(names = { "--debug" }, description = "Show detailed stack traces.")
    static boolean enableStackTrace;
    
    @Option(names = { "-v", "--verbose" }, description = "Be verbose. Multiple occurrences increase logging.")
    public void setVerbosity(boolean[] flag) {
    	// The "+ 2" is due to the default of the levels
        int loglevel = Math.min(flag.length + 2, LOG_LEVELS.length);
        Level level = LOG_LEVELS[loglevel-1];
        setAllLogLevels(level);
    }
    
    @Option(names = { "--quiet" }, description = "Turn off all logging.")
    public void setQuiet(boolean flag) {
    	setAllLogLevels(Level.OFF);
    }

    public static void main(String[] args) {
        CommandLine cmd = new CommandLine(new Main());
        for (var name : HiddenProofCommand.PROOF_READER_FNS.keySet()) {
            cmd.addSubcommand(name, new AbstractProofCommand.HiddenProofCommand());
            // By default, the subcommand name remains "proof"; this makes it the subcommand
            // name (more obvious which checker it is). It is not returned by "addSubcommand"!
            cmd.getSubcommands().get(name).setCommandName(name);
        }
        cmd.setUsageHelpAutoWidth(true);
        cmd.setExecutionExceptionHandler(new PrintExceptionMessageHandler());
        cmd.setCaseInsensitiveEnumValuesAllowed(true);
        if (args.length == 0) {
            cmd.usage(System.out);
            System.exit(1);
        }
        
        LOG.info(() -> String.format("Log level set to %s.", Logger.getGlobal().getLevel()));
        int exitCode = cmd.execute(args);
        LOG.fine("Exiting with code " + exitCode);
        System.exit(exitCode);
    }
}
