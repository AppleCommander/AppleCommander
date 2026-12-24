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

import org.applecommander.javafx.AppleCommanderFX;
import org.applecommander.util.BackupStrategy;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.Optional;
import java.util.prefs.Preferences;

public abstract class Settings {
    private static final String IMAGE_DIRECTORY_KEY = "image_directory";
    private static final String EXPORT_DIRECTORY_KEY = "export_directory";
    private static final String THEME_SELECTION = "theme_selection";
    private static final String EXPORT_OPTION = "export_option";
    private static final String IMPORT_DECODE_APPLESINGLE = "import_decode_applesingle";
    private static final String IMPORT_TOKENIZE_APPLESOFT = "import_tokenize_applesoft";
    private static final String BACKUP_STRATEGY_SELECTION = "backup_strategy";
    private static final String BACKUP_STRATEGY_DIRECTORY = "backup_directory";
    private static final String RECENT_FILES = "recent_files";

    public static Optional<File> getLastOpenedDirectory() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        String directoryPath = prefs.get(IMAGE_DIRECTORY_KEY, null);
        if (directoryPath == null || directoryPath.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new File(directoryPath));
    }

    public static void setLastOpenedDirectory(File directory) {
        Objects.requireNonNull(directory);
        if (directory.isDirectory()) {
            Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
            prefs.put(IMAGE_DIRECTORY_KEY, directory.getAbsolutePath());
        }
    }

    public static Optional<File> getLastExportDirectory() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        String directoryPath = prefs.get(EXPORT_DIRECTORY_KEY, null);
        if (directoryPath == null || directoryPath.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new File(directoryPath));
    }

    public static void setLastExportDirectory(File directory) {
        Objects.requireNonNull(directory);
        if (directory.isDirectory()) {
            Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
            prefs.put(EXPORT_DIRECTORY_KEY, directory.getAbsolutePath());
        }
    }

    public static Optional<ThemeSelection> getThemeSelection() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        String themeName = prefs.get(THEME_SELECTION, null);
        if (themeName == null || themeName.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(ThemeSelection.valueOf(themeName));
    }

    public static void setThemeSelection(ThemeSelection themeSelection) {
        Objects.requireNonNull(themeSelection);
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        prefs.put(THEME_SELECTION, themeSelection.name());
    }

    public static ExportOption getExportOption() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        String exportName = prefs.get(EXPORT_OPTION, null);
        if (exportName == null || exportName.isBlank()) {
            return ExportOption.RAW_BINARY;
        }
        return ExportOption.valueOf(exportName);
    }

    public static void setExportOption(ExportOption exportOption) {
        Objects.requireNonNull(exportOption);
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        prefs.put(EXPORT_OPTION, exportOption.name());
    }

    public static boolean isImportDecodeAppleSingle() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        return prefs.getBoolean(IMPORT_DECODE_APPLESINGLE, true);
    }

    public static void setImportDecodeAppleSingle(boolean importDecodeApplesingle) {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        prefs.putBoolean(IMPORT_DECODE_APPLESINGLE, importDecodeApplesingle);
    }

    public static boolean isImportTokenizeApplesoft() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        return prefs.getBoolean(IMPORT_TOKENIZE_APPLESOFT, true);
    }

    public static void setImportTokenizeApplesoft(boolean importTokenizeApplesoft) {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        prefs.putBoolean(IMPORT_TOKENIZE_APPLESOFT, importTokenizeApplesoft);
    }

    public static BackupStrategyOption getBackupStrategyOption() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        return BackupStrategyOption.valueOf(prefs.get(BACKUP_STRATEGY_SELECTION, BackupStrategyOption.DISABLED.name()));
    }

    public static Path getBackupStrategyDirectory() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        String directoryPath = prefs.get(BACKUP_STRATEGY_DIRECTORY, System.getProperty("user.dir"));
        return Paths.get(directoryPath);
    }

    public static BackupStrategy getBackupStrategy() {
        return switch (getBackupStrategyOption()) {
            case DISABLED -> BackupStrategy.none();
            case APPEND_BAK -> BackupStrategy.create("bak");
            case TO_DIRECTORY ->  BackupStrategy.create(getBackupStrategyDirectory().toString());
        };
    }

    public static void setBackupStrategyOption(BackupStrategyOption backupStrategyOption) {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        prefs.put(BACKUP_STRATEGY_SELECTION, backupStrategyOption.name());
    }

    public static void setBackupStrategyDirectory(Path path) {
        Objects.requireNonNull(path);
        if (path.toFile().isDirectory()) {
            Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
            prefs.put(BACKUP_STRATEGY_DIRECTORY, path.toString());
        }
    }

    /// The most recently opened disk images, newest first.
    public static RecentFiles getRecentFiles() {
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        return RecentFiles.decode(prefs.get(RECENT_FILES, null), RecentFiles.DEFAULT_LIMIT);
    }

    public static void setRecentFiles(RecentFiles recentFiles) {
        Objects.requireNonNull(recentFiles);
        Preferences prefs = Preferences.userNodeForPackage(AppleCommanderFX.class);
        prefs.put(RECENT_FILES, recentFiles.encode());
    }

    /// Remember an opened disk image at the top of the recent list.
    public static void addRecentFile(File file) {
        Objects.requireNonNull(file);
        setRecentFiles(getRecentFiles().add(file.getAbsolutePath()));
    }
}
