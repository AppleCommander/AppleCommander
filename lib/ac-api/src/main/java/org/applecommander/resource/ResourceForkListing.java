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

import org.applecommander.util.AppleCharacterSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/// A bounded, damage-tolerant reading of a GS/OS resource fork, for listing it.
///
/// [ResourceFork] reads a well-formed fork and throws when an offset points outside it. This
/// class reads the same structures (the 140-byte header, the map with its free list, and the
/// index of 20-byte references; Apple IIgs Toolbox Reference, volume 3, chapter 45) but checks
/// every offset against the fork first. What cannot be read is reported in [#problems()]
/// instead of thrown, and every resource whose reference could be read is listed, even if its
/// data lies outside the fork.
///
/// [#describe(Entry)] decodes the content of a few simple resource types as text: rVersion,
/// rComment, rText, rPString, rStringList, rCString and the GS/OS class 1 strings.
public final class ResourceForkListing {
    /// Most characters of decoded text shown for one resource.
    public static final int MAX_TEXT = 2000;

    private final byte[] fork;
    private final List<Entry> entries = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    private int version = -1;
    private long mapOffset = -1;
    private long mapSize = -1;
    private long indexSlots = -1;
    private long indexUsed = -1;

    /// One resource reference from the index. `inside` is false when the data the reference
    /// points at lies (partly) outside the fork.
    public record Entry(int type, long id, long offset, int attributes, long size, boolean inside) {
        /// The resource type's name ("rVersion") and description, when the type is known.
        public Optional<ResourceFork.ResourceInfo> info() {
            return Optional.ofNullable(ResourceFork.INFO.get(type));
        }
        public String name() {
            return info().map(ResourceFork.ResourceInfo::name).orElse("");
        }
    }

    private ResourceForkListing(byte[] fork) {
        this.fork = fork;
    }

    /// Read a resource fork. Never throws for damaged data.
    public static ResourceForkListing read(byte[] fork) {
        ResourceForkListing listing = new ResourceForkListing(fork == null ? new byte[0] : fork);
        listing.readFork();
        return listing;
    }

    public int forkSize() { return fork.length; }
    /// The header's version (0 for every fork the Resource Manager writes), or -1 if unread.
    public int version() { return version; }
    public long mapOffset() { return mapOffset; }
    public long mapSize() { return mapSize; }
    /// Slots in the index, or -1 if the map could not be read.
    public long indexSlots() { return indexSlots; }
    /// Slots the map says are used, or -1 if the map could not be read.
    public long indexUsed() { return indexUsed; }
    public List<Entry> entries() { return entries; }
    public List<String> problems() { return problems; }

    private void readFork() {
        if (fork.length == 0) {
            problems.add("The resource fork is empty.");
            return;
        }
        if (fork.length < ResourceFork.rFileRecSize) {
            problems.add(String.format("The fork is %d bytes, shorter than the %d-byte header.",
                    fork.length, ResourceFork.rFileRecSize));
            return;
        }
        version = (int) dword(0);
        if (version != 0) {
            problems.add(String.format("The header version is %d; only version 0 is known.", version));
        }
        mapOffset = dword(4);
        mapSize = dword(8);
        if (mapOffset < ResourceFork.rFileRecSize || mapOffset + 32 > fork.length) {
            problems.add(String.format("The map offset $%X lies outside the fork.", mapOffset));
            return;
        }
        long mapEnd = mapOffset + mapSize;
        if (mapSize < 32 || mapEnd > fork.length) {
            problems.add(String.format("The map (%d bytes at $%X) does not fit in the fork; reading what is there.",
                    mapSize, mapOffset));
            mapEnd = fork.length;
        }
        int map = (int) mapOffset;
        int toIndex = word(map + 14);
        indexSlots = dword(map + 20);
        indexUsed = dword(map + 24);
        long index = mapOffset + toIndex;
        if (toIndex < 32 || index > mapEnd) {
            problems.add(String.format("The index offset $%X lies outside the map.", toIndex));
            return;
        }
        long fits = (mapEnd - index) / ResourceFork.resRecSize;
        long slots = indexSlots;
        if (slots > fits) {
            problems.add(String.format("The index has %d slots, but only %d fit in the map.", indexSlots, fits));
            slots = fits;
        }
        for (long i = 0; i < slots; i++) {
            int r = (int) (index + i * ResourceFork.resRecSize);
            int type = word(r);
            if (type == 0) continue;        // an unused slot
            long id = dword(r + 2);
            long offset = dword(r + 6);
            int attributes = word(r + 10);
            long size = dword(r + 12);
            boolean inside = offset >= 0 && offset + size <= fork.length;
            if (!inside) {
                problems.add(String.format("Resource $%04X ID $%08X: its %d bytes at $%X lie outside the fork.",
                        type, id, size, offset));
            }
            entries.add(new Entry(type, id, offset, attributes, size, inside));
        }
        if (indexUsed >= 0 && entries.size() > indexUsed) {
            problems.add(String.format("The index lists %d resources; the map says %d are used.",
                    entries.size(), indexUsed));
        }
    }

    /// The bytes of a resource, or an empty array when they lie outside the fork.
    public byte[] data(Entry entry) {
        if (!entry.inside()) return new byte[0];
        byte[] data = new byte[(int) entry.size()];
        System.arraycopy(fork, (int) entry.offset(), data, 0, data.length);
        return data;
    }

    /// Decoded content of a simple resource as text lines, or an empty list when the type is
    /// not one this class decodes (or its data is unreadable).
    public List<String> describe(Entry entry) {
        if (!entry.inside()) return List.of();
        byte[] d = data(entry);
        List<String> lines = new ArrayList<>();
        switch (entry.type()) {
            case 0x8029 -> version(d, lines);                       // rVersion
            case 0x802A, 0x8016 -> text(d, 0, d.length, lines);     // rComment, rText
            case 0x8006 -> {                                         // rPString
                String s = pascal(d, 0);
                if (s != null) lines.add(quote(s));
            }
            case 0x8007 -> stringList(d, lines);                    // rStringList
            case 0x801D -> {                                         // rCString
                int end = 0;
                while (end < d.length && d[end] != 0) end++;
                lines.add(quote(chars(d, 0, end)));
            }
            case 0x8005, 0x8022 -> {                                 // rC1InputString, rWString
                if (d.length >= 2) {
                    int length = Math.min(u16(d, 0), d.length - 2);
                    lines.add(quote(chars(d, 2, length)));
                }
            }
            default -> { /* not decoded */ }
        }
        return lines;
    }

    /// rVersion: a version long (stored low byte first: non-final release number, stage,
    /// minor and bug-fix nibbles, major in BCD), a country word, the product name and a
    /// second string, both Pascal strings.
    private static void version(byte[] d, List<String> lines) {
        if (d.length < 6) {
            lines.add("(too short for a version resource)");
            return;
        }
        int release = d[0] & 0xff;
        int stage = d[1] & 0xff;
        int minor = (d[2] & 0xf0) >> 4;
        int bug = d[2] & 0x0f;
        int major = d[3] & 0xff;
        StringBuilder sb = new StringBuilder("Version ");
        sb.append(Integer.toHexString(major)).append('.').append(minor);
        if (bug != 0) sb.append('.').append(bug);
        switch (stage) {
            case 0x20 -> sb.append('d').append(release);
            case 0x40 -> sb.append('a').append(release);
            case 0x60 -> sb.append('b').append(release);
            case 0x80 -> { if (release != 0) sb.append('f').append(release); }
            default -> sb.append(String.format(" (stage $%02X, release %d)", stage, release));
        }
        sb.append(", country ").append(u16(d, 4));
        lines.add(sb.toString());
        String name = pascal(d, 6);
        if (name != null) {
            lines.add("Name: " + quote(name));
            String more = pascal(d, 7 + (d[6] & 0xff));
            if (more != null && !more.isEmpty()) lines.add("Info: " + quote(more));
        }
    }

    private static void stringList(byte[] d, List<String> lines) {
        if (d.length < 2) return;
        int count = u16(d, 0);
        int at = 2;
        for (int i = 0; i < count; i++) {
            String s = pascal(d, at);
            if (s == null) {
                lines.add(String.format("(%d of %d strings are readable)", i, count));
                return;
            }
            lines.add(String.format("%d: %s", i + 1, quote(s)));
            at += 1 + (d[at] & 0xff);
        }
    }

    /// Text with carriage returns ending lines, cut at [#MAX_TEXT] characters.
    private static void text(byte[] d, int from, int length, List<String> lines) {
        String text = chars(d, from, length);
        int total = text.length();
        boolean cut = total > MAX_TEXT;
        if (cut) text = text.substring(0, MAX_TEXT);
        for (String line : text.split("\r\n|\r|\n", -1)) lines.add(line);
        if (!lines.isEmpty() && lines.getLast().isEmpty()) lines.removeLast();
        if (cut) lines.add(String.format("(%d more characters)", total - MAX_TEXT));
    }

    /// A Pascal string at `at`, or null when its length byte or text lies outside the data.
    private static String pascal(byte[] d, int at) {
        if (at >= d.length) return null;
        int length = d[at] & 0xff;
        if (at + 1 + length > d.length) return null;
        return chars(d, at + 1, length);
    }

    /// IIgs (Mac OS Roman) characters as a string; control characters other than tab and
    /// carriage return are dropped.
    private static String chars(byte[] d, int from, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < from + length && i < d.length; i++) {
            int ch = d[i] & 0xff;
            if (ch == 0x0d) sb.append('\r');
            else if (ch == 0x09) sb.append('\t');
            else if (ch >= 0x20) sb.append(AppleCharacterSet.forIIGSChar(ch));
        }
        return sb.toString();
    }

    private static String quote(String s) {
        String shown = s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) + "..." : s;
        return "\"" + shown.replace("\r", "\\r") + "\"";
    }

    private static int u16(byte[] d, int at) {
        return (d[at] & 0xff) | (d[at + 1] & 0xff) << 8;
    }

    private int word(int at) {
        if (at < 0 || at + 2 > fork.length) return 0;
        return u16(fork, at);
    }

    private long dword(int at) {
        return word(at) | (long) word(at + 2) << 16;
    }
}
