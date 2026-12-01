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
package org.applecommander.resource;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.applecommander.filestore.FileEntry;
import org.applecommander.util.DataBuffer;
import org.applecommander.util.FileMagic;
import org.applecommander.util.IntegerTypeAdapter;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.Function;

/// Provides capabilities to read and retrieve resources from a resource fork.
///
/// @see "Apple IIGS Toolbox Reference, Volume 3, chapter 45"
public record ResourceFork(DataBuffer data, Header header, ResourceMap map) {
    public static final Map<Integer,ResourceInfo> INFO;
    public static final int rFileRecSize = 0x8c;
    public static final int blkRecSize = 0x08;
    public static final int resRecSize = 0x14;

    static {
        Gson gson = new GsonBuilder()
                .registerTypeAdapter(Integer.class, new IntegerTypeAdapter())
                .registerTypeAdapter(int.class, new IntegerTypeAdapter())
                .create();
        TypeToken<List<ResourceInfo>> typeToken = new TypeToken<>() {};
        try (InputStream inputStream = FileMagic.class.getResourceAsStream("/gsos-resources.json")) {
            Objects.requireNonNull(inputStream);
            List<ResourceInfo> infos = gson.fromJson(new InputStreamReader(inputStream), typeToken);
            Map<Integer,ResourceInfo> map = new HashMap<>();
            infos.forEach(info -> {
                map.put(info.type, info);
            });
            INFO = Collections.unmodifiableMap(map);
        }
        catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    public static ResourceFork read(FileEntry fileEntry) {
        return read(fileEntry.getResourceFork().orElseThrow());
    }
    public static ResourceFork read(DataBuffer data) {
        Header header = readHeader(data);
        ResourceMap map = readResourceMap(header, data);
        return new ResourceFork(data, header, map);
    }

    public static Header readHeader(DataBuffer data) {
        DataBuffer record = data.slice(0, rFileRecSize);
        int rFileVersion = record.readInt();
        int rFileToMap = record.readInt();
        int rFileMapSize = record.readInt();
        DataBuffer rFileMemo = record.readBuffer(128);
        return new Header(rFileVersion, rFileToMap, rFileMapSize, rFileMemo);
    }

    public static ResourceMap readResourceMap(Header header, DataBuffer data) {
        DataBuffer map = data.slice(header.rFileToMap(), header.rFileMapSize());
        int mapNext = map.readInt();
        int mapFlag = map.readUnsignedShort();
        int mapOffset = map.readInt();
        int mapSize = map.readInt();
        int mapToIndex = map.readUnsignedShort();
        int mapFileNum = map.readUnsignedShort();
        int mapID = map.readUnsignedShort();
        int mapIndexSize = map.readInt();
        int mapIndexUsed = map.readInt();
        int mapFreeListSize = map.readUnsignedShort();
        int mapFreeListUsed = map.readUnsignedShort();
        List<FreeBlock> mapFreeList = readFreeBlocks(map, mapFreeListSize);
        map.position(mapToIndex);
        List<ResourceReference> mapIndex = readResourceReferences(map, mapIndexSize);
        return new ResourceMap(mapNext, mapFlag, mapOffset, mapSize, mapToIndex, mapFileNum, mapID,
                mapIndexSize, mapIndexUsed, mapFreeListSize, mapFreeListUsed, mapFreeList, mapIndex);
    }

    public static List<FreeBlock> readFreeBlocks(DataBuffer map, int count) {
        List<FreeBlock> list = new ArrayList<>();
        while (count-- > 0) {
            DataBuffer data = map.readBuffer(blkRecSize);
            int blkOffset = data.readInt();
            int blkSize = data.readInt();
            list.add(new FreeBlock(blkOffset, blkSize));
        }
        return list;
    }

    public static List<ResourceReference> readResourceReferences(DataBuffer map, int count) {
        List<ResourceReference> list = new ArrayList<>();
        while (count-- > 0) {
            DataBuffer data = map.readBuffer(resRecSize);
            int resType = data.readUnsignedShort();
            // A NIL value indicates the last used entry in the array.
            if (resType == 0) break;
            int resID = data.readInt();
            int resOffset = data.readInt();
            int resAttr = data.readUnsignedShort();
            int resSize = data.readInt();
            int resHandle = data.readInt();
            list.add(new ResourceReference(resType, resID, resOffset, resAttr, resSize, resHandle));
        }
        return list;
    }

    /// Find and create a specific type of resource. Pass in the constructor that uses a `DataBuffer` to read
    /// and interpret the data.
    ///
    /// As an example:
    ///
    /// ```
    /// TEFormat teFormat = resourceFork.find(0x8012, 0x1, TEFormat::new);
    /// ```
    public <T> Optional<T> find(int resType, int resID, Function<DataBuffer,T> createFn) {
        for (ResourceReference resRef : map.mapIndex) {
            if (resRef.resType == resType && resRef.resID == resID) {
                data.position(resRef.resOffset);
                return Optional.of(createFn.apply(data));
            }
        }
        return Optional.empty();
    }
    /// Get the list of all resources in the resource fork.
    public List<ResourceReference> getResourceReferences() {
        return Collections.unmodifiableList(map.mapIndex);
    }
    /// Pull the raw data (bytes) for the requested resource.
    public DataBuffer get(ResourceReference resRef) {
        return data.slice(resRef.resOffset, resRef.resSize);
    }

    public record Header(int rFileVersion, int rFileToMap, int rFileMapSize, DataBuffer rFileMemo) {}
    public record ResourceMap(int mapNext, int mapFlag, int mapOffset, int mapSize, int mapToIndex,
                              int mapFileNum, int mapID, int mapIndexSize, int mapIndexUsed, int mapFreeListSize,
                              int mapFreeListUsed, List<FreeBlock> mapFreeList, List<ResourceReference> mapIndex) {}
    public record FreeBlock(int blkOffset, int blkLength) {}
    public record ResourceReference(int resType, int resID, int resOffset, int resAttr, int resSize, int resHandle) {
        public ResourceInfo getInfo() {
            return INFO.get(resType);
        }
    }
    public record ResourceInfo(int type, String name, String description) {}
}
