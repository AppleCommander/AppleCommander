/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2003-2022 by Robert Greene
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
package com.webcodepro.applecommander.util;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskFullException;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.compare.ComparisonResult;
import com.webcodepro.applecommander.storage.compare.DiskDiff;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.*;
import org.applecommander.image.NibbleImage;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test AppleUtil.
 */
public class AppleUtilTest {
	/**
	 * These constants were pulled from Applesoft itself.
	 */
	@Test
	public void testApplesoftFloat() {
		testApplesoftFloat(1.0, 0x8100000000L);
		testApplesoftFloat(10.0, 0x8420000000L);
		testApplesoftFloat(0.5, 0x8000000000L);
		testApplesoftFloat(-0.5, 0x8080000000L);
		testApplesoftFloat(0.25, 0x7F00000000L);
		testApplesoftFloat(-32768.0, 0x9080000000L);
		testApplesoftFloat(99999999.9, 0x9B3EBC1FFDL);
		testApplesoftFloat(999999999.0, 0x9E6E6B27FDL);
		testApplesoftFloat(1000000000.0, 0x9E6E6B2800L);
		testApplesoftFloat(Math.sqrt(0.5), 0x803504F334L);
		testApplesoftFloat(Math.sqrt(2.0), 0x813504F334L);
		testApplesoftFloat(Math.log(2.0), 0x80317217F8L);
		testApplesoftFloat(Math.PI / 2, 0x81490FDAA2L);
		testApplesoftFloat(Math.PI * 2, 0x83490FDAA2L);
	}
	
	protected void testApplesoftFloat(double question, long correctAnswer) {
		byte[] testAnswer = AppleUtil.getApplesoftFloat(question);
		long answer = testAnswer[0] & 0xff;
		answer <<= 8;
		answer |= testAnswer[1] & 0xff;
		answer <<= 8;
		answer |= testAnswer[2] & 0xff;
		answer <<= 8;
		answer |= testAnswer[3] & 0xff;
		answer <<= 8;
		answer |= testAnswer[4] & 0xff;
		// Allow some variance = +/- 1 (that would be the least-significant bit)
		if (Math.abs(answer - correctAnswer) > 1) {
			fail("Numbers should match - " + question); //$NON-NLS-1$
		}
	}
	
	@Test
	public void testChangeDosImageOrder() throws DiskFullException {
		// Straight DOS disk in standard DOS order
        Source source1 = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new-disk").get();
        TrackSectorDevice device1 = new OrderedTrackSectorDevice(source1, SectorOrder.DOS);
		DosFormatDisk dosDiskDosOrder = DosFormatDisk.create("dostemp.dsk", device1)[0];
		FileEntry fileEntry = dosDiskDosOrder.createFile();
		fileEntry.setFilename("TESTFILE"); //$NON-NLS-1$
		fileEntry.setFiletype("T"); //$NON-NLS-1$
		fileEntry.setFileData("This is a test file.".getBytes()); //$NON-NLS-1$
		// A duplicate - then we change it to a NIB disk image...
        Source source2 = DataBufferSource.create(DiskConstants.APPLE_140KB_NIBBLE_DISK, "new-disk").get();
        TrackSectorDevice device2 = TrackSectorNibbleDevice.create(new NibbleImage(source2), 16);
		DosFormatDisk dosDiskNibbleOrder = DosFormatDisk.create("dostemp2.nib", device2)[0];
        AppleUtil.changeOrderBySector(device1, device2);
		// Confirm that these disks are identical:
        ComparisonResult result = DiskDiff.create(dosDiskDosOrder, dosDiskDosOrder)
                .selectCompareByTrackSectorGeometry().compare();
        assertEquals(0, result.getDifferenceCount(), "Expected disks to have no differences");
	}

	@Test
	public void testChangeProdosImageOrder() throws DiskFullException {
		// Straight ProDOS disk in standard ProDOS block order
		Source source1 = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new-disk").get();
		ProdosFormatDisk prodosDiskDosOrder = ProdosFormatDisk.create("prodostemp.po",  //$NON-NLS-1$
			"prodostemp", //$NON-NLS-1$
			new ProdosOrderedBlockDevice(source1, BlockDevice.STANDARD_BLOCK_SIZE))[0];
		FileEntry fileEntry = prodosDiskDosOrder.createFile();
		fileEntry.setFilename("TESTFILE"); //$NON-NLS-1$
		fileEntry.setFiletype("TXT"); //$NON-NLS-1$
		fileEntry.setFileData("This is a test file.".getBytes()); //$NON-NLS-1$
		// A duplicate - then we change it to a NIB disk image...
		Source source2 = DataBufferSource.create(DiskConstants.APPLE_140KB_NIBBLE_DISK, "new-disk").get();
		TrackSectorDevice nibbleDevice = TrackSectorNibbleDevice.create(new NibbleImage(source2), 16);
        TrackSectorDevice skewedDevice = SkewedTrackSectorDevice.physicalToPascalSkew(nibbleDevice);
		ProdosFormatDisk prodosDiskNibbleOrder = ProdosFormatDisk.create("prodostemp2.nib", //$NON-NLS-1$
			"prodostemp2", //$NON-NLS-1$
			new TrackSectorToBlockAdapter(skewedDevice, TrackSectorToBlockAdapter.BlockStyle.PRODOS))[0];
		AppleUtil.changeOrderByBlock(prodosDiskDosOrder.get(BlockDevice.class).orElseThrow(),
			prodosDiskNibbleOrder.get(BlockDevice.class).orElseThrow());
		// Confirm that these disks are identical:
		ComparisonResult result = DiskDiff.create(prodosDiskDosOrder, prodosDiskNibbleOrder)
		        .selectCompareByBlockGeometry().compare();
		assertEquals(0, result.getDifferenceCount(), "Expected disks to have no differences");
	}
	
	@Test
	public void testGetHexDump_expectedWidth() {
        final int expectedWidth = 76;
        
        // Setup an array of all byte values
	    byte[] data = new byte[256];
	    for (int i=0; i<data.length; i++) {
	        data[i] = (byte)i;
	    }

	    // Ensure the width is expected and there are no control characters
	    String result = AppleUtil.getHexDump(data);
	    String[] lines = result.split("\n");
	    for (String line : lines) {
            System.out.println(line);
	        if (line.startsWith("$")) {
	            assertEquals(expectedWidth, line.length());
	            line.chars().forEach(i -> assertTrue(i >= ' ', Integer.toString(i)));
	        }
	    }
	}

	@Test
	public void testGetWordValue_beyondEdge() {
		byte[] data = new byte[] { 0x01, 0x02, 0x03, 0x04 };

		assertEquals(0x0201, AppleUtil.getWordValue(data, 0));
		assertEquals(0x0302, AppleUtil.getWordValue(data, 1));
		assertEquals(0x0403, AppleUtil.getWordValue(data, 2));
		assertEquals(0x0000, AppleUtil.getWordValue(data, 3));
		assertEquals(0x0000, AppleUtil.getWordValue(data, 4));
	}

	@Test
	public void testGetNiceFilename_staysOneNameInItsFolder() {
		assertEquals("SUPER QUESTINTRO", AppleUtil.getNiceFilename("SUPER QUEST/INTRO"));
		assertEquals("....ESCAPE", AppleUtil.getNiceFilename("../../ESCAPE"));
		assertEquals("....ESCAPE", AppleUtil.getNiceFilename("..\\..\\ESCAPE"));
		assertEquals("CEVIL", AppleUtil.getNiceFilename("C:\\EVIL"));
		assertEquals("__", AppleUtil.getNiceFilename(".."));
		assertEquals("__ ", AppleUtil.getNiceFilename(".. "));
		assertEquals("_", AppleUtil.getNiceFilename("."));
		assertEquals("_", AppleUtil.getNiceFilename(""));
		assertEquals("_", AppleUtil.getNiceFilename("/"));
		assertEquals("HELLO", AppleUtil.getNiceFilename("HEL\u0007LO"));
		assertEquals("A.B", AppleUtil.getNiceFilename("A.B"));
	}
}
