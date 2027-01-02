/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2002-2022 by Robert Greene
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
package com.webcodepro.applecommander.storage.os.prodos;

import com.webcodepro.applecommander.util.AppleUtil;

/**
 * Represents the ProDOS volume directory header.
 * <p>
 * Date created: Oct 5, 2002 10:58:24 PM
 * @author Rob Greene
 */
public class ProdosVolumeDirectoryHeader extends ProdosCommonDirectoryHeader {
	/**
	 * Offset (within the header entry) of the GS/OS lowercase flags for the
	 * volume name.
	 */
	public static final int VOLUME_CASE_OFFSET = 0x16;

	/**
	 * Constructor for ProdosVolumeDirectoryHeaderEntry.
	 */
	public ProdosVolumeDirectoryHeader(ProdosFormatDisk disk) {
		super(disk, 2);
	}

	/**
	 * Return the name of this volume.
	 */
	public String getVolumeName() {
		return getName();
	}
	
	/**
	 * Set the name of this volume.
	 * The name is stored in uppercase; lowercase letters are recorded in the
	 * GS/OS lowercase flags.
	 */
	public void setVolumeName(String volumeName) {
		byte[] data = readFileEntry();
		AppleUtil.setProdosString(data, 0, volumeName.toUpperCase(), 15);
		setGsosCaseBits(data, VOLUME_CASE_OFFSET, volumeName);
		writeFileEntry(data);
	}

	/**
	 * The volume directory header keeps the GS/OS lowercase flags in the
	 * reserved word at entry offset $16 (block offset $1A), not in the
	 * version bytes as file entries and subdirectory headers do.
	 */
	@Override
	public int getGsosCaseBits() {
		return AppleUtil.getWordValue(readFileEntry(), VOLUME_CASE_OFFSET);
	}

	/**
	 * Get the block number of the bit map.
	 */
	public int getBitMapPointer() {
		return AppleUtil.getWordValue(readFileEntry(), 0x23);
	}

	/**
	 * Set the block number of the bit map.
	 */
	public void setBitMapPointer(int blockNumber) {
		byte[] data = readFileEntry();
		AppleUtil.setWordValue(data, 0x23, blockNumber);
		writeFileEntry(data);
	}

	/**
	 * Get the total number of blocks on this volume (only valid for volume directory block).
	 */
	public int getTotalBlocks() {
		return AppleUtil.getWordValue(readFileEntry(), 0x25);
	}

	/**
	 * Set the total number of blocks on this volume (only valid for volume directory block).
	 */
	public void setTotalBlocks(int totalBlocks) {
		byte[] data = readFileEntry();
		AppleUtil.setWordValue(data, 0x25, totalBlocks);
		writeFileEntry(data);
	}
}
