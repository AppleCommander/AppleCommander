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
import org.applecommander.converter.AppleWorksDatabaseBuilder;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.applecommander.converter.AppleWorksDatabaseBuilder.skip;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Export synthetic AppleWorks databases to CSV through the suggested filter.
 */
public class AppleWorksDataBaseFileFilterTest {
	@Test
	public void csvHasOneRowPerRecordWithEveryCategory() throws Exception {
		byte[] adb = AppleWorksDatabaseBuilder.classic("Name", "Note", "Count")
				.standard("default name", "default note", "0")
				.record("Ann", skip(1), "3")
				.record("Say \"hi\"", "a,b")
				.record(skip(2), "9")
				.build();
		assertEquals("""
				"Name","Note","Count"
				"Ann",,"3"
				"Say \"\"hi\"\"","a,b",
				,,"9"
				""", export(adb));
	}

	@Test
	public void appleWorks5DatabaseExports() throws Exception {
		byte[] adb = AppleWorksDatabaseBuilder.wide("Name", "Count")
				.record("Ann", "3")
				.build();
		assertEquals("""
				"Name","Count"
				"Ann","3"
				""", export(adb));
	}

	private static String export(byte[] data) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("adb.po", "ADB",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "adb").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("BIRDS");
		entry.setFiletype("ADB");
		entry.setFileData(data);
		assertInstanceOf(AppleWorksDataBaseFileFilter.class, entry.getSuggestedFilter());
		byte[] csv = entry.getSuggestedFilter().filter(entry);
		return new String(csv, StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
	}
}
