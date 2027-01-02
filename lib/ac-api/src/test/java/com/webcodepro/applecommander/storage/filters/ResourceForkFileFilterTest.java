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
package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.resource.ResourceFork;
import org.applecommander.resource.ResourceForkListing;
import org.applecommander.source.DataBufferSource;
import org.applecommander.util.DataBuffer;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Listing the resource fork of a GS/OS extended file. Every fork is built
 * here, in the layout the Apple IIgs Toolbox Reference (volume 3, chapter 45)
 * gives: a 140-byte header, the map, then the resources' data.
 */
public class ResourceForkFileFilterTest {
	@Test
	public void listsAndDecodesSimpleResources() throws Exception {
		byte[] fork = sampleFork();
		// The fork is one upstream's reader accepts as well.
		assertEquals(6, ResourceFork.read(DataBuffer.wrap(fork)).getResourceReferences().size());

		ProdosFileEntry entry = store("TOOL", new byte[] { 1, 2, 3 }, fork);
		ResourceForkFileFilter filter = new ResourceForkFileFilter();
		String text = text(filter.filter(entry));
		assertEquals("TOOL.resources.txt", filter.getSuggestedFileName(entry));

		assertTrue(text.startsWith("Resource fork of TOOL: " + String.format("%,d", fork.length)
				+ " bytes, 6 resources (index of 8 slots, 6 used)\n"), text);
		assertTrue(text.contains(row(0x8029, "rVersion", 1)), text);
		assertTrue(text.contains("       Version 1.2.3b4, country 0\n"
				+ "       Name: \"Bird Tool\"\n"
				+ "       Info: \"Copyright 1991\"\n"), text);
		assertTrue(text.contains(row(0x802a, "rComment", 1)), text);
		assertTrue(text.contains("       First line\n       Second line\n"), text);
		assertTrue(text.contains(row(0x8006, "rPString", 0x10)), text);
		assertTrue(text.contains("       \"Hello\"\n"), text);
		assertTrue(text.contains(row(0x8007, "rStringList", 0x07ff0001L)), text);
		assertTrue(text.contains("       1: \"One\"\n       2: \"Two\"\n"), text);
		assertTrue(text.contains(row(0x8016, "rText", 2)), text);
		assertTrue(text.contains("       Plain text\n"), text);
		// rIcon is named but not decoded; attributes are shown as stored.
		assertTrue(text.contains(row(0x8001, "rIcon", 1)), text);
		assertTrue(text.contains(String.format("%8d  $C000%n", 4).replace("\r\n", "\n") + "$8029"), text);
		assertFalse(text.contains("Problems:"), text);
	}

	@Test
	public void unknownTypeIsListedWithoutName() {
		byte[] fork = new Fork().add(0x7001, 1, 0, new byte[12]).build();
		ResourceForkListing listing = ResourceForkListing.read(fork);
		assertEquals(1, listing.entries().size());
		assertEquals("", listing.entries().getFirst().name());
		assertTrue(listing.describe(listing.entries().getFirst()).isEmpty());
		assertTrue(listing.problems().isEmpty());
	}

	@Test
	public void fileWithoutResourceFork() throws Exception {
		ProdosFileEntry entry = store("PLAIN", new byte[] { 1, 2, 3 }, null);
		assertEquals("PLAIN has no resource fork.\n", text(new ResourceForkFileFilter().filter(entry)));
	}

	@Test
	public void emptyResourceFork() throws Exception {
		ProdosFileEntry entry = store("EMPTY", new byte[] { 1 }, new byte[0]);
		String text = text(new ResourceForkFileFilter().filter(entry));
		assertTrue(text.contains("The resource fork is empty."), text);
	}

	@Test
	public void damagedForksDoNotThrow() {
		byte[] fork = sampleFork();
		// Truncated inside the header.
		assertProblem(Arrays.copyOf(fork, 100), "shorter than the 140-byte header");
		// Map offset outside the fork.
		byte[] badMap = fork.clone();
		putInt(badMap, 4, 0x10000);
		assertProblem(badMap, "map offset");
		// Map size past the end: what is there is still read.
		byte[] longMap = fork.clone();
		putInt(longMap, 8, 0x10000);
		ResourceForkListing listing = assertProblem(longMap, "does not fit");
		assertEquals(6, listing.entries().size());
		// A resource whose data lies outside the fork is listed but not decoded.
		byte[] badResource = fork.clone();
		int firstReference = 140 + 32 + 4;
		putInt(badResource, firstReference + 6, 0x00ffff00);
		listing = assertProblem(badResource, "lie outside the fork");
		assertEquals(6, listing.entries().size());
		assertFalse(listing.entries().getFirst().inside());
		assertTrue(listing.describe(listing.entries().getFirst()).isEmpty());
		// An index larger than the map.
		byte[] bigIndex = fork.clone();
		putInt(bigIndex, 140 + 20, 0x7fffffff);
		listing = assertProblem(bigIndex, "slots, but only");
		assertEquals(6, listing.entries().size());
		// Truncated in the middle of the resources' data.
		ResourceForkListing cut = assertProblem(Arrays.copyOf(fork, fork.length - 20), "lie outside the fork");
		assertTrue(cut.entries().stream().anyMatch(ResourceForkListing.Entry::inside));
		// Garbage everywhere after the header.
		byte[] garbage = fork.clone();
		Arrays.fill(garbage, 140, garbage.length, (byte) 0xff);
		assertDoesNotThrow(() -> ResourceForkListing.read(garbage));
		// Resources that are too short for their type.
		byte[] shortVersion = new Fork().add(0x8029, 1, 0, new byte[] { 0, (byte) 0x80 })
				.add(0x8007, 1, 0, new byte[] { 3, 0, 2, 'A', 'B', 9 }).build();
		ResourceForkListing shortOnes = ResourceForkListing.read(shortVersion);
		assertEquals(List.of("(too short for a version resource)"), shortOnes.describe(shortOnes.entries().get(0)));
		assertEquals(List.of("1: \"AB\"", "(1 of 3 strings are readable)"), shortOnes.describe(shortOnes.entries().get(1)));
	}

	@Test
	public void damagedForkThroughTheFilter() throws Exception {
		byte[] fork = sampleFork();
		putInt(fork, 140 + 32 + 4 + 6, 0x00ffff00);
		ProdosFileEntry entry = store("BROKEN", new byte[0], fork);
		String text = text(new ResourceForkFileFilter().filter(entry));
		assertTrue(text.contains("$8001  rIcon"), text);
		assertTrue(text.contains("\nProblems:\n  Resource $8001 ID $00000001"), text);
		assertTrue(text.contains("Version 1.2.3b4"), text);
	}

	/** The start of a listing row: type, name and ID. */
	private static String row(int type, String name, long id) {
		return String.format("$%04X  %-18s  $%08X  ", type, name, id);
	}

	private static ResourceForkListing assertProblem(byte[] fork, String expected) {
		ResourceForkListing listing = assertDoesNotThrow(() -> ResourceForkListing.read(fork));
		assertTrue(listing.problems().stream().anyMatch(p -> p.contains(expected)),
				() -> "expected \"" + expected + "\" in " + listing.problems());
		return listing;
	}

	/** rIcon, rVersion, rComment, rPString, rStringList and rText. */
	static byte[] sampleFork() {
		return new Fork()
				.add(0x8001, 1, 0xc000, new byte[] { 0, 0, 0, 0 })
				.add(0x8029, 1, 0, concat(new byte[] { 4, 0x60, 0x23, 0x01, 0, 0 },
						pascal("Bird Tool"), pascal("Copyright 1991")))
				.add(0x802a, 1, 0, "First line\rSecond line\r".getBytes(StandardCharsets.US_ASCII))
				.add(0x8006, 0x10, 0, pascal("Hello"))
				.add(0x8007, 0x07ff0001L, 0, concat(new byte[] { 2, 0 }, pascal("One"), pascal("Two")))
				.add(0x8016, 2, 0, "Plain text".getBytes(StandardCharsets.US_ASCII))
				.build();
	}

	/** Builds a fork: header, map (32 fixed bytes, no free blocks, 8 index slots), data. */
	static class Fork {
		private record Resource(int type, long id, int attributes, byte[] data) {}
		private final List<Resource> resources = new ArrayList<>();

		Fork add(int type, long id, int attributes, byte[] data) {
			resources.add(new Resource(type, id, attributes, data));
			return this;
		}

		byte[] build() {
			int slots = 8;
			int toIndex = 32 + 4;
			int mapSize = toIndex + slots * 20 + 2;
			int dataStart = 140 + mapSize;
			int dataLength = resources.stream().mapToInt(r -> r.data().length).sum();
			byte[] fork = new byte[dataStart + dataLength];
			putInt(fork, 4, 140);
			putInt(fork, 8, mapSize);
			int m = 140;
			putInt(fork, m + 6, 140);
			putInt(fork, m + 10, mapSize);
			putShort(fork, m + 14, toIndex);
			putInt(fork, m + 20, slots);
			putInt(fork, m + 24, resources.size());
			int at = dataStart;
			int r = m + toIndex;
			for (Resource resource : resources) {
				putShort(fork, r, resource.type());
				putInt(fork, r + 2, (int) resource.id());
				putInt(fork, r + 6, at);
				putShort(fork, r + 10, resource.attributes());
				putInt(fork, r + 12, resource.data().length);
				System.arraycopy(resource.data(), 0, fork, at, resource.data().length);
				at += resource.data().length;
				r += 20;
			}
			return fork;
		}
	}

	private static byte[] pascal(String s) {
		byte[] bytes = s.getBytes(StandardCharsets.US_ASCII);
		byte[] p = new byte[bytes.length + 1];
		p[0] = (byte) bytes.length;
		System.arraycopy(bytes, 0, p, 1, bytes.length);
		return p;
	}

	private static byte[] concat(byte[]... parts) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (byte[] part : parts) out.writeBytes(part);
		return out.toByteArray();
	}

	private static String text(byte[] data) {
		return new String(data, StandardCharsets.UTF_8).replace("\r\n", "\n");
	}

	private static ProdosFileEntry store(String name, byte[] data, byte[] resourceFork) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("gs.po", "GS",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "gs").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename(name);
		entry.setFiletype("BIN");
		if (resourceFork == null) entry.setFileData(data);
		else entry.setFileData(data, resourceFork);
		return entry;
	}

	private static void putShort(byte[] data, int offset, int value) {
		data[offset] = (byte) value;
		data[offset + 1] = (byte) (value >> 8);
	}

	private static void putInt(byte[] data, int offset, int value) {
		putShort(data, offset, value);
		putShort(data, offset + 2, value >> 16);
	}
}
