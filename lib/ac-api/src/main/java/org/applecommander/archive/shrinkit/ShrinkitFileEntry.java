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
package org.applecommander.archive.shrinkit;

import org.applecommander.filestore.ContentType;
import org.applecommander.filestore.Directory;
import org.applecommander.filestore.FileEntry;
import org.applecommander.filestore.FileStore;
import org.applecommander.shrinkit.HeaderBlock;
import org.applecommander.shrinkit.ThreadFormat;
import org.applecommander.shrinkit.ThreadKind;
import org.applecommander.shrinkit.ThreadRecord;
import org.applecommander.transfer.ProdosAttributes;
import org.applecommander.ui.ProdosUtils;
import org.applecommander.util.Container;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.FileMagic;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Date;
import java.util.Optional;

public class ShrinkitFileEntry implements FileEntry {
    private final ShrinkitFileStore fileStore;
    private final HeaderBlock headerBlock;

    public ShrinkitFileEntry(ShrinkitFileStore fileStore, HeaderBlock headerBlock) {
        this.fileStore = fileStore;
        this.headerBlock = headerBlock;
    }

    @Override
    public Directory getParent() {
        return fileStore.getRootDirectory();
    }

    @Override
    public boolean isDeleted() {
        return false;
    }

    @Override
    public FileStore getFileStore() {
        return fileStore;
    }

    @Override
    public String getName() {
        return headerBlock.getFilename();
    }

    @Override
    public long getSize() {
        return headerBlock.getUncompressedSize();
    }

    /// The file type as ProDOS names it. `file_type` and `extra_type` hold what the operating
    /// system returned when the file was archived (Apple File Type Note $E0/$8002), and the GS/OS
    /// file system translators return ProDOS-equivalent types for every file system. The NuFX
    /// Addendum confirms GS/ShrinkIt records "the ProDOS type/auxtype rather than the full HFS file
    /// type and creator", so the ProDOS name is right whatever `file_sys_id` says. See
    /// [#getMacTypeCreatorText()] for the Macintosh type of a file from an HFS volume.
    public String getFileTypeText() {
        return ProdosUtils.getFileTypeText((int) headerBlock.getFileType(), (int) headerBlock.getExtraType(), getStorageType());
    }

    /// The Macintosh file type and creator, as "TYPE/CRTR", when the record carries them, or an
    /// empty string. Files from an HFS volume (and HFS files copied to ProDOS) have a GS/OS option
    /// list whose first eight bytes are the Finder file type and creator, big-endian. The NuFX
    /// Addendum's rule: the file system is ProDOS or HFS, the option list is at least 16 bytes, and
    /// the second four bytes are nonzero. ID 5 is accepted as well as 6 because the file type note
    /// gives HFS as 5, though GS/ShrinkIt writes the GS/OS value, 6.
    public String getMacTypeCreatorText() {
        int id = headerBlock.getFileSysId();
        byte[] list = headerBlock.getOptionListBytes();
        if ((id != 1 && id != 5 && id != 6) || list == null || list.length < 16) {
            return "";
        }
        if (list[4] == 0 && list[5] == 0 && list[6] == 0 && list[7] == 0) {
            return "";
        }
        return fourCharacters(list, 0) + "/" + fourCharacters(list, 4);
    }
    private static String fourCharacters(byte[] bytes, int offset) {
        StringBuilder text = new StringBuilder();
        for (int i = offset; i < offset + 4; i++) {
            int ch = bytes[i] & 0xff;
            text.append(ch >= 0x20 && ch < 0x7f ? (char) ch : '.');
        }
        return text.toString();
    }

    public int getStorageType() {
        return headerBlock.getStorageType();
    }
    public String getStorageTypeText() {
        return ProdosUtils.getStorageTypeText (getStorageType());
    }
    public long getExtraType() {
        return headerBlock.getExtraType();
    }
    public Date getArchiveWhen() {
        return headerBlock.getArchiveWhen();
    }
    public String getThreadFormatText() {
        return headerBlock.getDataForkThreadRecord()
            .or(headerBlock::getResourceForkThreadRecord)
            .map(ThreadRecord::getThreadFormat)
            .map(ThreadFormat::getName)
            .orElse("?");
    }
    public long getCompressedSize() {
        return headerBlock.getCompressedSize();
    }
    public int getDataForkCrc() {
        return headerBlock.getDataForkThreadRecord()
            .map(ThreadRecord::getThreadCrc)
            .orElse(0);
    }
    public int getResourceForkCrc() {
        return headerBlock.getResourceForkThreadRecord()
            .map(ThreadRecord::getThreadCrc)
            .orElse(0);
    }
    public int getFileSysId() {
        return headerBlock.getFileSysId();
    }
    /// The name of the file system the file came from. ShrinkItArchive 2.4's own text switched on
    /// the separator word instead of the ID, so the name is worked out here. GS/ShrinkIt writes the
    /// GS/OS file system IDs, where 5 is MFS and 6 is HFS (the NuFX file type note has them reversed).
    public String getFileSysIdText() {
        return switch (headerBlock.getFileSysId()) {
            case 1 -> "ProDOS/SOS";
            case 2 -> "DOS 3.3";
            case 3 -> "DOS 3.2";
            case 4 -> "Apple II Pascal";
            case 5 -> "Macintosh MFS";
            case 6 -> "Macintosh HFS";
            case 7 -> "Lisa File System";
            case 8 -> "Apple CP/M";
            case 10 -> "MS-DOS";
            case 11 -> "High Sierra";
            case 12 -> "ISO 9660";
            case 13 -> "AppleShare";
            default -> "Reserved";
        };
    }
    public int getFileSysInfo() {
        return headerBlock.getFileSysInfo();
    }
    public long getAccess() {
        return headerBlock.getAccess();
    }
    public String getAccessText() {
        return ProdosUtils.getAccessText((int)getAccess());
    }
    public Date getCreateWhen() {
        return headerBlock.getCreateWhen();
    }
    public Date getModWhen() {
        return headerBlock.getModWhen();
    }

    private byte[] decompress(ThreadRecord record) {
        try {
            return record.readThreadData();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public DataBuffer getDataFork() {
        return headerBlock.getDataForkThreadRecord()
            .map(this::decompress)
            .map(DataBuffer::wrap)
            .orElseGet(() -> DataBuffer.create(0));
    }

    @Override
    public ProdosAttributes getProdosAttributes() {
        return ProdosAttributes.builder()
                .name(getName())
                .size(getSize())
                .access((int)getAccess())
                .auxType((int)getExtraType())
                .fileType((int)headerBlock.getFileType())
                .creation(getCreateWhen())
                .modification(getModWhen())
                .get();
    }

    @Override
    public Optional<DataBuffer> getResourceFork() {
        return headerBlock.getResourceForkThreadRecord()
            .map(this::decompress)
            .map(DataBuffer::wrap);
    }

    /// Return the type of content, if known. It should never return null; use UNKNOWN if not known.
    /// @see ContentType
    @Override
    public ContentType getContentType() {
        Optional<ThreadRecord> record = headerBlock.getDataForkThreadRecord();
        if (record.isPresent() && record.get().getThreadKind() == ThreadKind.DISK_IMAGE) {
            return ContentType.DISK_IMAGE;
        }
        ContentType contentType = FileMagic.getProdosContentType((int) headerBlock.getFileType(), (int) headerBlock.getExtraType());
        if (contentType == ContentType.UNKNOWN) {
            contentType = FileMagic.identifyContentType(getName());
        }
        return contentType;
    }

    @Override
    public <T> Optional<T> get(Class<T> iface) {
        return Container.get(iface, headerBlock);
    }
}
