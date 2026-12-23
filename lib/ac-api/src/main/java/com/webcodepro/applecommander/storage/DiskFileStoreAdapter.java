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
package com.webcodepro.applecommander.storage;

import com.webcodepro.applecommander.storage.os.cpm.CpmFileEntry;
import com.webcodepro.applecommander.storage.os.cpm.CpmFormatDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFileEntry;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.gutenberg.GutenbergFileEntry;
import com.webcodepro.applecommander.storage.os.gutenberg.GutenbergFormatDisk;
import com.webcodepro.applecommander.storage.os.nakedos.NakedosFileEntry;
import com.webcodepro.applecommander.storage.os.nakedos.NakedosFormatDisk;
import com.webcodepro.applecommander.storage.os.pascal.PascalFileEntry;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosDirectoryEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import com.webcodepro.applecommander.storage.os.rdos.RdosFileEntry;
import com.webcodepro.applecommander.storage.os.rdos.RdosFormatDisk;
import org.applecommander.capability.Capability;
import org.applecommander.change.ChangeRegistry;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.Device;
import org.applecommander.device.TrackSectorDevice;
import org.applecommander.filestore.*;
import org.applecommander.filestore.FileEntry;
import org.applecommander.transfer.ProdosAttributes;
import org.applecommander.ui.DisplayColumn;
import org.applecommander.ui.DisplayMode;
import org.applecommander.usage.ComputedBlockUsage;
import org.applecommander.usage.ComputedDiskUsage;
import org.applecommander.usage.ComputedSectorUsage;
import org.applecommander.usage.UsageType;
import org.applecommander.util.Container;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.FileMagic;
import org.applecommander.util.InformationGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/// The `DiskFileStoreAdapter` is a shim that allows `FormattedDisk` to be mapped into the
/// new/evolving `FileStore` and associated interface(s).
/// The intent is that this is a short-term strategy.
/// @see FileStore
/// @see FormattedDisk
public class DiskFileStoreAdapter extends ChangeRegistry<FileStore.FileStoreChangeEvent> implements FileStore {
    private final FormattedDisk disk;
    private final ComputedDiskUsage usage;

    public DiskFileStoreAdapter(FormattedDisk disk) {
        this.disk = disk;
        // Prep the DiskUsage shims
        final Optional<TrackSectorDevice> trackSectorDevice = disk.get(TrackSectorDevice.class);
        final Optional<BlockDevice> blockDevice = disk.get(BlockDevice.class);
        this.usage = switch (disk) {
            case DosFormatDisk dos -> new ComputedSectorUsage(trackSectorDevice.orElseThrow().getGeometry(), populator -> {
                final byte[] vtoc = dos.readVtoc();
                trackSectorDevice.ifPresent(device -> {
                    device.performRange(0, 0, device.getGeometry().sectorsPerDisk(),
                        (t,s,_) -> populator.setUsage(t,s, dos.isSectorUsed(t,s,vtoc) ? UsageType.USED : UsageType.FREE));
                });
            });
            case ProdosFormatDisk prodos -> new ComputedBlockUsage(blockDevice.orElseThrow().getGeometry(), populator -> {
                final byte[] bitmap = prodos.readVolumeBitMap();
                for (int b = 0; b < prodos.getBitmapLength(); b++) {
                    populator.setUsage(b, prodos.isBlockUsed(bitmap, b) ? UsageType.USED : UsageType.FREE);
                }
            });
            // Current implementation of GutenbergFormatDisk and NakedosFormatDisk simply marks everything as used.
            case GutenbergFormatDisk _ -> new ComputedSectorUsage(trackSectorDevice.orElseThrow().getGeometry(), populator -> {
                trackSectorDevice.ifPresent(device -> {
                    device.performRange(0, 0, device.getGeometry().sectorsPerDisk(),
                            (t,s,_) -> populator.setUsage(t, s, UsageType.USED));
                });
            });
            case NakedosFormatDisk _ -> new ComputedSectorUsage(trackSectorDevice.orElseThrow().getGeometry(), populator -> {
                trackSectorDevice.ifPresent(device -> {
                    device.performRange(0, 0, device.getGeometry().sectorsPerDisk(),
                            (t,s,_) -> populator.setUsage(t, s, UsageType.USED));
                });
            });
            // CP/M, Pascal, and RDOS all synthesize the bitmap. So we do too!
            case CpmFormatDisk cpm -> new ComputedBlockUsage(blockDevice.orElseThrow().getGeometry(), setupBlockUsage(cpm));
            case PascalFormatDisk pascal -> new ComputedBlockUsage(blockDevice.orElseThrow().getGeometry(), setupBlockUsage(pascal));
            case RdosFormatDisk rdos -> new ComputedBlockUsage(blockDevice.orElseThrow().getGeometry(), setupBlockUsage(rdos));
            default -> throw new IllegalArgumentException("Unsupported format disk");
        };
        addChangeListener(usage);
    }

    /// This is a helper method to make configure the `BlockUsage` for the disk. Note that it can be refreshed
    /// based on a change event occurring in the `FileStore`.
    private Consumer<ComputedBlockUsage.UsagePopulator> setupBlockUsage(FormattedDisk formattedDisk) {
        return populator -> {
            int block = 0;
            FormattedDisk.DiskUsage diskUsage = formattedDisk.getDiskUsage();
            while (diskUsage.hasNext()) {
                diskUsage.next();
                populator.setUsage(block++, diskUsage.isUsed() ? UsageType.USED : UsageType.FREE);
            }
        };
    }

    void notifyChangeListeners(ChangeType changeType) {
        notifyChangeListeners(new FileStoreChangeEvent(this, changeType));
    }

    @Override
    public <T> Optional<T> get(Class<T> iface) {
        return Container.get(iface, disk, usage);
    }

    @Override
    public String getType() {
        return disk.getFormat();
    }

    @Override
    public String getLabel() {
        return disk.getDiskName();
    }

    @Override
    public DiskDirectoryAdapter getRootDirectory() {
        return new DiskDirectoryAdapter(this, null, disk);
    }

    @Override
    public String getPathSeparator() {
        return disk instanceof ProdosFormatDisk ? "/" : "";
    }

    @Override
    public boolean can(Capability capability) {
        return switch (capability) {
            case CREATE_FILES -> disk.canCreateFile();
            case DELETE_FILES -> disk.canDeleteFile();
            case CREATE_DIRECTORIES -> disk.canCreateDirectories();
            case SUPPORTS_DIRECTORIES -> disk.canHaveDirectories();
            case SUPPORTS_DELETED_FILES -> disk.supportsDeletedFiles();
            case WRITE_FILES -> disk.canWriteFileData();
            default -> false;
        };
    }

    /// Translate the "legacy" `FormattedDisk` `FileColumnHeader` to the new `DisplayColumn` structure.
    /// Note that we need to track what has been seen as well as where it comes from and the index
    /// values in order to replicate most of the capability. This does not solve for type since the
    /// old API pre-formats everything as a String.
    @Override
    public List<DisplayColumn> getDisplayColumns() {
        DisplayColumn.Builder<DiskFileEntryAdapter> builder = DisplayColumn.builder(DiskFileEntryAdapter.class);
        for (int displayMode : List.of(FormattedDisk.FILE_DISPLAY_NATIVE,
                                       FormattedDisk.FILE_DISPLAY_DETAIL)) {
            List<FormattedDisk.FileColumnHeader> headers = disk.getFileColumnHeaders(displayMode);
            DisplayMode mode = DisplayMode.DETAIL;
            if (displayMode == FormattedDisk.FILE_DISPLAY_NATIVE) {
                mode = DisplayMode.NATIVE;
            }
            for (int i = 0; i<headers.size(); i++) {
                var header = headers.get(i);
                String title = header.getTitle();
                if (title == null || title.trim().isEmpty()) {
                    title = "Locked?";
                }
                final int headerIndex = i;
                Function<DiskFileEntryAdapter,String> getValueFn = entry ->
                        entry.fileEntry.getFileColumnData(displayMode).get(headerIndex);
                DisplayColumn.ColumnBuilder<DiskFileEntryAdapter> column = switch (header.getAlignment()) {
                    case FormattedDisk.FileColumnHeader.ALIGN_CENTER -> builder.center(title);
                    case FormattedDisk.FileColumnHeader.ALIGN_RIGHT -> builder.right(title);
                    default -> builder.left(title);
                };
                column.string(getValueFn).mode(mode).done();
            }
        }
        return builder.toList();
    }

    @Override
    public List<InformationGroup> information() {
        InformationGroup.Builder builder = InformationGroup.builder("File Store Adapter");
        // Transformation
        for (FormattedDisk.DiskInformation info : disk.getDiskInformation()) {
            builder.item(info.getLabel()).value(info.getValue());
        }
        // All of these have a Device, so share it as well
        return builder.get(disk.get(Device.class).orElseThrow());
    }

    /// The `DiskFileEntryAdapter` is a shim that allows a `com.webcodepro.applecommander.storage.FileEntry`
    /// to be mapped into the new/evolving `FileEntry` / `WritableFileEntry` and associated interface(s).
    /// @see com.webcodepro.applecommander.storage.FileEntry
    /// @see FileEntry
    public static class DiskFileEntryAdapter implements WritableFileEntry {
        private final DiskFileStoreAdapter adapter;
        private final DiskDirectoryAdapter parent;
        private final com.webcodepro.applecommander.storage.FileEntry fileEntry;
        private final DiskDirectoryAdapter subdirectory;

        public DiskFileEntryAdapter(DiskFileStoreAdapter adapter, DiskDirectoryAdapter parent,
                                    com.webcodepro.applecommander.storage.FileEntry fileEntry) {
            this.adapter = adapter;
            this.parent = parent;
            this.fileEntry = fileEntry;
            if (fileEntry instanceof ProdosDirectoryEntry prodosDirectoryEntry) {
                this.subdirectory = new DiskDirectoryAdapter(adapter, parent, prodosDirectoryEntry);
            }
            else {
                this.subdirectory = null;
            }
        }
        @Override
        public DiskDirectoryAdapter getParent() {
            return parent;
        }
        @Override
        public FileStore getFileStore() {
            return adapter;
        }
        @Override
        public <T> Optional<T> get(Class<T> iface) {
            return Container.get(iface, subdirectory);
        }
        @Override
        public DataBuffer getDataFork() {
            return DataBuffer.wrap(fileEntry.getFileData());
        }
        @Override
        public ProdosAttributes getProdosAttributes() {
            ProdosAttributes.Builder builder = ProdosAttributes.builder()
                    .name(fileEntry.getFilename())
                    .size(fileEntry.getSize())
                    .locked(fileEntry.isLocked());
            switch (fileEntry) {
                case CpmFileEntry cpm -> {
                    if (CpmFileEntry.TEXT_FILETYPES.contains(cpm.getFiletype())) {
                        builder.TXT();
                    }
                    else {
                        builder.BIN(cpm.getAddress());
                    }
                }
                case DosFileEntry dos -> {
                    switch (dos.getFiletype()) {
                        case "B" -> builder.BIN(dos.getAddress());
                        case "A" -> builder.BAS(0x0801);
                        case "I" -> builder.INT().auxType(0x0c00);
                        case "T" -> builder.TXT();
                        case "R" -> builder.REL();
                        case "S","a","b" -> builder.BIN(0x0000);
                    }
                }
                case GutenbergFileEntry _ -> builder.TXT();
                case NakedosFileEntry nakedos -> builder.BIN(nakedos.getAddress());
                case PascalFileEntry pascal -> {
                    if (pascal.getFiletype().equals("text")) {
                        builder.TXT();
                    }
                    else {
                        builder.BIN(pascal.getAddress());
                    }
                    builder.modification(pascal.getModificationDate());
                }
                case ProdosFileEntry prodos -> {
                    builder.fileType(prodos.getFiletypeByte())
                           .auxType(prodos.getAuxiliaryType())
                           .access(prodos.getAccessByte())
                           .creation(prodos.getCreationDate())
                           .modification(prodos.getLastModificationDate());
                }
                case RdosFileEntry rdos -> {
                    switch (rdos.getFiletype()) {
                        case "S" -> builder.BIN(0x0000);
                        case "A" -> builder.BAS(rdos.getAddress());
                        case "B" -> builder.BIN(rdos.getAddress());
                        case "T" -> builder.TXT();
                    }
                }
                default -> throw new IllegalStateException("Unexpected file entry: " + fileEntry.getClass().getName());
            }
            return builder.get();
        }
        @Override
        public void setDataFork(DataBuffer fileData) {
            try {
                fileEntry.setFileData(fileData.asBytes());
                adapter.notifyChangeListeners(ChangeType.DATA_UPDATED);
            } catch (DiskFullException e) {
                throw new RuntimeException(e);
            }
        }
        @Override
        public void setResourceFork(DataBuffer data) {
            throw new RuntimeException("Not supported by the legacy AppleCommander.");
        }
        @Override
        public boolean isDeleted() {
            return fileEntry.isDeleted();
        }
        @Override
        public String getName() {
            return fileEntry.getFilename();
        }
        @Override
        public void setName(String name) {
            fileEntry.setFilename(name);
            adapter.notifyChangeListeners(ChangeType.ATTRIBUTES_UPDATED);
        }
        @Override
        public long getSize() {
            return fileEntry.getSize();
        }
        @Override
        public ContentType getContentType() {
            if (fileEntry instanceof ProdosFileEntry prodosFileEntry) {
                return FileMagic.getProdosContentType(prodosFileEntry.getFiletypeByte(),
                                                      prodosFileEntry.getAuxiliaryType());
            }
            // Other disks (DOS 3.3 and the rest) already map their types to ProDOS ones
            // (an Applesoft "A" file is BAS $0801); use that, so their files get viewers too.
            try {
                ProdosAttributes attributes = getProdosAttributes();
                if (attributes.fileType() != 0) {
                    return FileMagic.getProdosContentType(attributes.fileType(), attributes.auxType());
                }
            } catch (RuntimeException e) {
                // A type that cannot be mapped is simply not known.
            }
            return ContentType.UNKNOWN;
        }
    }
    /// The `DiskDirectoryEntryAdapter` is a shim that allows a `FormattedDisk` or `DirectoryEntry` to be mapped into the
    /// new/evolving `Directory` / `WritableDirectory` and associated interface(s).
    /// @see DirectoryEntry
    /// @see Directory
    public static class DiskDirectoryAdapter implements WritableDirectory {
        private final DiskFileStoreAdapter adapter;
        private final DiskDirectoryAdapter parent;
        private final com.webcodepro.applecommander.storage.DirectoryEntry directoryEntry;

        public DiskDirectoryAdapter(DiskFileStoreAdapter adapter, DiskDirectoryAdapter parent,
                                    com.webcodepro.applecommander.storage.DirectoryEntry directoryEntry) {
            this.adapter = adapter;
            this.parent = parent;
            this.directoryEntry = directoryEntry;
        }
        @Override
        public Optional<Directory> getParent() {
            return Optional.ofNullable(parent);
        }
        @Override
        public List<FileEntry> getFiles() {
            try {
                List<FileEntry> entries = new ArrayList<>();
                for (var file : directoryEntry.getFiles()) {
                    entries.add(new DiskFileEntryAdapter(adapter, parent, file));
                }
                return entries;
            } catch (DiskException e) {
                throw new RuntimeException(e);
            }
        }
        @Override
        public DiskFileStoreAdapter getFileStore() {
            return adapter;
        }
        @Override
        public String getName() {
            return directoryEntry.getDirname();
        }
        @Override
        public WritableDirectory createDirectory(String directoryName) {
            try {
                com.webcodepro.applecommander.storage.DirectoryEntry newDirectory = directoryEntry.createDirectory(directoryName);
                adapter.notifyChangeListeners(ChangeType.FILE_CREATED);
                return new DiskDirectoryAdapter(adapter, this, newDirectory);
            } catch (DiskException e) {
                throw new RuntimeException(e);
            }
        }
        @Override
        public WritableFileEntry createFile(String fileName) {
            try {
                com.webcodepro.applecommander.storage.FileEntry fileEntry = directoryEntry.createFile();
                fileEntry.setFilename(fileName);
                adapter.notifyChangeListeners(ChangeType.FILE_CREATED);
                return new DiskFileEntryAdapter(adapter, this, fileEntry);
            } catch (DiskException e) {
                throw new RuntimeException(e);
            }
        }

        @Override
        public WritableFileEntry createFrom(ProdosAttributes prodosAttributes) {
            if (directoryEntry.canCreateFile()) {
                try {
                    FormattedDisk disk = directoryEntry.getFormattedDisk();
                    com.webcodepro.applecommander.storage.FileEntry fileEntry = directoryEntry.createFile();
                    fileEntry.setFilename(disk.getSuggestedFilename(prodosAttributes.name()));
                    fileEntry.setFiletype(disk.toNativeFiletype(prodosAttributes.fileTypeText()));
                    fileEntry.setAddress(prodosAttributes.auxType());
                    // Locked, as ProDOS shows it, when it may not be destroyed, renamed or written.
                    fileEntry.setLocked((prodosAttributes.access() & 0xc2) == 0);
                    if (prodosAttributes.dataFork().isPresent()) {
                        fileEntry.setFileData(prodosAttributes.dataFork().get().asBytes());
                    }
                    // After the data, which sets the modification date to now.
                    applyDates(fileEntry, prodosAttributes);
                    adapter.notifyChangeListeners(ChangeType.FILE_CREATED);
                    return new DiskFileEntryAdapter(adapter, this, fileEntry);
                } catch (DiskException ex) {
                    throw new RuntimeException(ex);
                }
            } else {
                // Generic error
                return WritableDirectory.super.createFrom(prodosAttributes);
            }
        }

        /// Keep the copied file's dates on disks that store them: ProDOS keeps the creation and
        /// modification dates, Pascal the modification date. A missing date leaves the one the
        /// disk gave the new file (today).
        static void applyDates(com.webcodepro.applecommander.storage.FileEntry fileEntry,
                               ProdosAttributes prodosAttributes) {
            switch (fileEntry) {
                case ProdosFileEntry prodos -> {
                    if (prodosAttributes.creation() != null) {
                        prodos.setCreationDate(prodosAttributes.creation());
                    }
                    if (prodosAttributes.modified() != null) {
                        prodos.setLastModificationDate(prodosAttributes.modified());
                    }
                }
                case PascalFileEntry pascal -> {
                    if (prodosAttributes.modified() != null) {
                        pascal.setModificationDate(prodosAttributes.modified());
                    }
                }
                default -> {
                    // DOS 3.3 and the other disks keep no file dates.
                }
            }
        }

        @Override
        public void deleteFile(FileEntry fileEntry) {
            if (fileEntry instanceof DiskFileEntryAdapter fileAdapter) {
                fileAdapter.fileEntry.delete();
                adapter.notifyChangeListeners(ChangeType.FILE_DELETED);
            } else {
                throw new RuntimeException("unexpected file entry type: " + fileEntry);
            }
        }
    }
}

