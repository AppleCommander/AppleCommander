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
import org.applecommander.converter.AppleWorksSpreadsheetBuilder;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.applecommander.converter.AppleWorksSpreadsheetBuilder.number;
import static org.applecommander.converter.AppleWorksSpreadsheetBuilder.ref;
import static org.applecommander.converter.AppleWorksSpreadsheetBuilder.tokens;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Export synthetic AppleWorks spreadsheets to CSV through the suggested filter.
 */
public class AppleWorksSpreadSheetFileFilterTest {
	@Test
	public void cellsKeepTheirRowsAndColumns() throws Exception {
		byte[] asp = new AppleWorksSpreadsheetBuilder(30)
				.row(1).label("Name").skip(1).constant(3)
				.row(3).label("say \"hi\"")
				.build();
		assertEquals("""
				"Name",,3

				"say \"\"hi\"\""
				""", export(asp));
	}

	@Test
	public void formulasNameTheRightCells() throws Exception {
		byte[] asp = new AppleWorksSpreadsheetBuilder(0)
				.row(1).constant(2.5).formula(5, tokens(ref(-1, 0), 0xf8, number(2)))
				.build();
		assertEquals("""
				2.5,"A1*2"
				""", export(asp));
	}

	@Test
	public void rowNumbersPast999HaveNoGroupingComma() throws Exception {
		byte[] asp = new AppleWorksSpreadsheetBuilder(0)
				.row(1000).constant(1).formula(2, tokens(ref(-1, 0), 0xf6, number(1)))
				.build();
		String[] lines = export(asp).split("\n");
		assertEquals(1000, lines.length);
		assertEquals("1,\"A1000+1\"", lines[999]);
	}

	@Test
	public void appleWorks5SpreadsheetExports() throws Exception {
		byte[] asp = new AppleWorksSpreadsheetBuilder(40)
				.row(1).label("Bird").constant(7)
				.build();
		assertEquals("""
				"Bird",7
				""", export(asp));
	}

	private static String export(byte[] data) throws Exception {
		ProdosFormatDisk disk = ProdosFormatDisk.create("asp.po", "ASP",
				new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "asp").get(),
						BlockDevice.STANDARD_BLOCK_SIZE))[0];
		ProdosFileEntry entry = disk.createFile();
		entry.setFilename("COUNTS");
		entry.setFiletype("ASP");
		entry.setFileData(data);
		assertInstanceOf(AppleWorksSpreadSheetFileFilter.class, entry.getSuggestedFilter());
		byte[] csv = entry.getSuggestedFilter().filter(entry);
		return new String(csv, StandardCharsets.ISO_8859_1).replace("\r\n", "\n");
	}
}
