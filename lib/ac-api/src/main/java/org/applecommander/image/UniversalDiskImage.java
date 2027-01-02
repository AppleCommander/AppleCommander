/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2025 by Robert Greene and others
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
package org.applecommander.image;

import com.webcodepro.applecommander.storage.DiskConstants;
import org.applecommander.capability.Capability;
import org.applecommander.hint.Hint;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.applecommander.util.Container;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.InformationGroup;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class UniversalDiskImage implements Source {
    public static final String AC_CREATOR = "~AC~";
    public static final int MAGIC = 0x32494d47;     // "2IMG" marker
    public static final int HEADER_SIZE = 0x40;     // documented header size
    public static final int HEADER_SIZE_ALT = 0x34; // found in KeyWin.2mg

    private final Source source;
    private final Info info;
    private final Set<Hint> hints;

    /// Create a 2IMG ProDOS disk image.
    public static UniversalDiskImage create(int imageSize, String name) {
        Source source = DataBufferSource.create(imageSize+HEADER_SIZE, name).get();
        DataBuffer header = source.readBytes(0, HEADER_SIZE);
        // 0000: "2IMG"
        header.writeIntBE(MAGIC);
        // 0004: creator
        header.writeFixedLengthString(AC_CREATOR, 4);
        // 0008: 40 00 (header size)
        header.writeShort(HEADER_SIZE);
        // 000A: 01 00 (version)
        header.writeShort(1);
        // 000C: nn 00 00 00 (1 = ProDOS)
        header.writeInt(1);
        // 0010: flags (don't have to set)
        header.writeInt(0);
        // 0014: prodos blocks
        header.writeInt(imageSize / DiskConstants.BLOCK_SIZE);
        // 0018: 40 00 00 00 (offset to disk data)
        header.writeInt(HEADER_SIZE);
        // 001C: nn nn nn nn (bytes of disk data)
        header.writeInt(imageSize);
        return new UniversalDiskImage(source);
    }

    public UniversalDiskImage(Source source) {
        this.source = source;

        DataBuffer header = source.readBytes(0, HEADER_SIZE);
        if (header.readIntBE() != MAGIC) {
            throw new RuntimeException("magic bytes do not match for 2IMG");
        }
        String creator = header.readFixedLengthString(4);
        int headerSize = header.readUnsignedShort();
        assert(headerSize == HEADER_SIZE || headerSize == HEADER_SIZE_ALT);
        int version = header.readUnsignedShort();
        assert(version == 0 || version == 1);
        int imageFormat = header.readInt();
        int flags = header.readInt();
        int prodosBlocks = header.readInt();
        int dataOffset = header.readInt();
        int dataLength = header.readInt();
        int commentOffset = header.readInt();
        int commentLength = header.readInt();
        int creatorOffset = header.readInt();
        int creatorLength = header.readInt();

        String comment = "";
        if (commentOffset > 0 && commentLength > 0) {
            DataBuffer commentBuffer = source.readBytes(commentOffset, commentLength);
            comment = commentBuffer.readFixedLengthString(commentLength);
        }
        DataBuffer creatorData = DataBuffer.create(0);
        if (creatorOffset > 0 && creatorLength > 0) {
            creatorData = source.readBytes(creatorOffset, creatorLength);
        }
        this.info = new Info(creator, headerSize, version, imageFormat, flags, prodosBlocks,
                dataOffset, dataLength, comment, creatorData);
        Hint order = switch(info.imageFormat()) {
            case 0 -> Hint.DOS_SECTOR_ORDER;
            case 1 -> Hint.PRODOS_BLOCK_ORDER;
            case 2 -> Hint.NIBBLE_SECTOR_ORDER;
            default -> throw new RuntimeException("unexpected 2IMG image format: " + info.imageFormat());
        };
        this.hints = Set.of(order, Hint.UNIVERSAL_DISK_IMAGE);
    }

    public Info getInfo() {
        return info;
    }

    @Override
    public boolean can(Capability capability) {
        return source.can(capability);
    }

    @Override
    public int getSize() {
        return source.getSize() - HEADER_SIZE;
    }

    @Override
    public String getName() {
        return source.getName();
    }

    @Override
    public <T> Optional<T> get(Class<T> iface) {
        return Container.get(iface, source, info);
    }

    @Override
    public boolean is(Hint hint) {
        return hints.contains(hint);
    }

    @Override
    public DataBuffer readAllBytes() {
        return source.readBytes(this.info.dataOffset, this.info.dataLength);
    }

    @Override
    public DataBuffer readBytes(int offset, int length) {
        return source.readBytes(this.info.dataOffset + offset, length);
    }

    @Override
    public void writeBytes(int offset, DataBuffer data) {
        source.writeBytes(this.info.dataOffset + offset, data);
    }

    @Override
    public void replaceAllBytes(DataBuffer data) {
        source.replaceAllBytes(data);
    }

    @Override
    public boolean hasChanged() {
        return source.hasChanged();
    }

    @Override
    public void hasChanged(boolean hasChanged) {
        source.hasChanged(hasChanged);
    }

    /// The whole image: the 2IMG header, the disk data and any comment or creator data.
    /// [#readAllBytes()] is the disk data only.
    public DataBuffer readContainerBytes() {
        return source.readAllBytes();
    }

    @Override
    public void save() throws IOException {
        source.save();
    }

    @Override
    public List<InformationGroup> information() {
        Info info = getInfo();
        return InformationGroup.builder("Universal Disk Image (2IMG/2MG)")
            .item("Creator ID").value("%s (%s)", info.creator(),
                switch(info.creator()) {
                    case "!nfc" -> "ASIMOV2";
                    case "B2TR" -> "Bernie [] the Rescue";
                    case "CdrP" -> "CiderPress";
                    case "CPII" -> "CiderPress II";
                    case "CTKG" -> "Catakig";
                    case "ShIm" -> "Shelly's ImageMaker";
                    case "WOOF" -> "Sweet 16";
                    case "XGS!" -> "XGS";
                    case AC_CREATOR -> "AppleCommander";
                    default -> "Unknown";
                })
            .item("Version").value(info.version())
            .item("Image Format").value("%d (%s)", info.imageFormat(),
                switch(info.imageFormat()) {
                    case 0 -> "DOS 3.3 sector order";
                    case 1 -> "ProDOS sector order";
                    case 2 -> "Nibble data";
                    default -> "Unknown";
                })
            .item("Flags").value("$%02x (%s locked; volume %d)", info.flags(),
                    info.isLocked() ? "is" : "is not", info.getDosVolumeNumber())
            .item("ProDOS Blocks").value(info.prodosBlocks())
            .item("Data Offset & Length").value("$%08x & %08x", info.dataOffset(), info.dataLength())
            .item("Comment").value(info.comment())
            .get(source);
    }

    public record Info(String creator, int headerSize, int version, int imageFormat, int flags,
                       int prodosBlocks, int dataOffset, int dataLength, String comment, DataBuffer creatorData) {
        public boolean isDOSOrdered() {
            return imageFormat == 0;
        }
        public boolean isProdosOrdered() {
            return imageFormat == 1;
        }
        public boolean isNibbleOrder() {
            return imageFormat == 2;
        }
        public boolean isLocked() {
            return flags < 0;   // bit 31 is sign bit for Java int
        }
        public int getDosVolumeNumber() {
            if (isDOSOrdered() && (flags & 0x10) != 0) {
                int volume = flags & 0xff;
                if (volume == 0) volume = 0xff;
                return volume;
            }
            return 0;
        }
    }

    public static class Factory implements Source.Factory {
        @Override
        public Optional<Source> fromObject(Object object) {
            return Optional.empty();
        }

        @Override
        public Optional<Source> fromSource(Source source) {
            if (source.getSize() > HEADER_SIZE) {
                DataBuffer header = source.readBytes(0, HEADER_SIZE);
                if (header.getIntBE(0) != MAGIC) {
                    // Need the magic bytes!
                }
                else if (header.getUnsignedShort(8) != HEADER_SIZE
                         && header.getUnsignedShort(8) != HEADER_SIZE_ALT) {
                    // Expecting header size to match
                }
                else if (header.getUnsignedShort(10) > 1) {
                    // We only have seen versions 0 and 1
                }
                else if (header.getInt(0x18) + header.getInt(0x1c) > source.getSize()) {
                    // We at least expect data to be a valid size within the file
                }
                else {
                    return Optional.of(new UniversalDiskImage(source));
                }
            }
            return Optional.empty();
        }
    }
}
