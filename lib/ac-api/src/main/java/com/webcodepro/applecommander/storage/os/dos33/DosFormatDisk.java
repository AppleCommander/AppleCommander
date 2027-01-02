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
package com.webcodepro.applecommander.storage.os.dos33;

import com.webcodepro.applecommander.storage.*;
import com.webcodepro.applecommander.util.AppleUtil;
import com.webcodepro.applecommander.util.TextBundle;
import org.applecommander.device.*;
import org.applecommander.source.Source;
import org.applecommander.util.Container;
import org.applecommander.util.DataBuffer;

import java.util.*;

import static com.webcodepro.applecommander.storage.DiskConstants.SECTOR_SIZE;

/**
 * Manages a disk that is in Apple DOS 3.3 format.
 * <p>
 * Date created: Oct 4, 2002 12:29:23 AM
 * @author Rob Greene
 *
 * Changed at: Dec 1, 2017
 * @author Lisias Toledo
 */
public class DosFormatDisk extends FormattedDisk {
	private final TextBundle textBundle = StorageBundle.getInstance();
	/**
	 * Indicates the index of the track in the location array.
	 */	
	public static final int TRACK_LOCATION_INDEX = 0;
	/**
	 * Indicates the index of the sector in the location array.
	 */	
	public static final int SECTOR_LOCATION_INDEX = 1;
	/**
	 * The standard DOS 3.3 catalog track.
	 */
	public static final int CATALOG_TRACK = 17;
	/**
	 * The standard VTOC sector.
	 */
	public static final int VTOC_SECTOR = 0;
	/**
	 * The standard track/sector pairs in a track/sector list.
	 */
	public static final int TRACK_SECTOR_PAIRS = 122;
	/**
	 * The list of filetypes available.
	 */
	private static final String[] FILE_TYPES = {
			"T", "A", "I", "B",
			"S", "R", "a", "b"
		};
	private static final Map<String,String> FILE_TYPE_MAPPING = Map.of(
				"T", "TXT",
				"I", "INT",
				"A", "BAS",
				"B", "BIN",
				"S", "$F1",
				"R", "REL",
				"a", "$F2",
				"b", "$F3"
		);
	/**
	 * Use this inner interface for managing the disk usage data.
	 * This off-loads format-specific implementation to the implementing class.
	 */
	private class DosDiskUsage implements DiskUsage {
		private int[] location = null;
		public boolean hasNext() {
			return location == null
				|| (location[TRACK_LOCATION_INDEX] < getTracks()
				&& location[SECTOR_LOCATION_INDEX] < getSectors());
		}
		public void next() {
			if (location == null) {
				location = new int[2];
			} else {
				location[SECTOR_LOCATION_INDEX]++;
				if (location[SECTOR_LOCATION_INDEX] >= getSectors()) {
					location[SECTOR_LOCATION_INDEX] = 0;
					location[TRACK_LOCATION_INDEX]++;
				}
			}
		}
		/**
		 * Get the free setting for the bitmap at the current location.
		 */
		public boolean isFree() {
			if (location == null || location.length != 2) {
				throw new IllegalArgumentException(StorageBundle.getInstance()
						.get("DosFormatDisk.InvalidDimensionError")); //$NON-NLS-1$
			}
			return isSectorFree(location[TRACK_LOCATION_INDEX], 
				location[SECTOR_LOCATION_INDEX], readVtoc());
		}
		public boolean isUsed() {
			return !isFree();
		}
	}

    private final TrackSectorDevice device;
    private final int catalogTrack;

	/**
	 * Constructor for DosFormatDisk.
	 */
	public DosFormatDisk(String filename, TrackSectorDevice device, int catalogTrack) {
		super(filename, device.get(Source.class).orElseThrow());
        this.device = device;
        this.catalogTrack = catalogTrack;
	}

    @Override
    public <T> Optional<T> get(Class<T> iface) {
        return Container.get(iface, device, new DosDiskCheck(this, device));
    }

    /**
	 * Create a DosFormatDisk.  All DOS disk images are expected to
	 * be 140K in size.
	 */
	public static DosFormatDisk[] create(String filename, TrackSectorDevice device) {
		DosFormatDisk disk = new DosFormatDisk(filename, device, CATALOG_TRACK);
		disk.format();
		return new DosFormatDisk[] { disk };
	}

    /**
     * Create a DosFormatDisk on 800K image.
     * Note that we allow the BlockDevice to be passed in order to support 2IMG, DC, and PO images.
     */
    public static DosFormatDisk[] create(String filename, BlockDevice device, TrackSectorToBlockStrategy... strategies) {
        assert strategies.length == 2;
        assert device.getGeometry().blocksOnDevice() == 1600;
        DosFormatDisk disk1 = new DosFormatDisk(filename, new BlockToTrackSectorAdapter(device, strategies[0]), CATALOG_TRACK);
        disk1.format();
        DosFormatDisk disk2 = new DosFormatDisk(filename, new BlockToTrackSectorAdapter(device, strategies[1]), CATALOG_TRACK);
        disk2.format();
        return new DosFormatDisk[] { disk1, disk2 };
    }

    /**
	 * Identify the operating system format of this disk as DOS 3.x.
	 * @see com.webcodepro.applecommander.storage.FormattedDisk#getFormat()
	 */
	public String getFormat() {
		byte[] vtoc = readVtoc();
		int version = Byte.toUnsignedInt(vtoc[3]);
		return String.format("DOS 3.%d", version);
	}

	/**
	 * Retrieve a list of files.
	 * @throws DiskException
	 * @see com.webcodepro.applecommander.storage.FormattedDisk#getFiles()
	 */
	public List<FileEntry> getFiles() throws DiskException {
		List<FileEntry> list = new ArrayList<>();
		byte[] vtoc = readVtoc();
		int track = AppleUtil.getUnsignedByte(vtoc[1]);
		int sector = AppleUtil.getUnsignedByte(vtoc[2]);
        int sectorsPerTrack = AppleUtil.getUnsignedByte(vtoc[0x35]);
        if (sector == 0 && track != 0) {
            // Some folks "hid" the catalog by setting the pointer to T17,S0 - try and adjust
            sector = sectorsPerTrack-1;
        }
        if (sector != 0 && track == 0) {
            // Some folks zeroed out the next track field, so try the same as VTOC (T17)
            track = catalogTrack;
        }
		final Set<Coordinate> visits = new HashSet<>();
		while (sector != 0) { // bug fix: iterate through all catalog _sectors_
			// Prevents a recursive catalog crawling.
			final Coordinate address = Coordinate.trackAndSector(track, sector);
			if (visits.contains(address)) {
				throw new DiskCorruptException(this.getFilename(), DiskCorruptException.Kind.RECURSIVE_DIRECTORY_STRUCTURE, address);
			}
			else {
				visits.add(address);
			}

			byte[] catalogSector = readSector(track, sector);
			int offset = 0x0b;
			while (offset < 0xff) {	// iterate through all entries
				if (catalogSector[offset] == 0) {
					// Mimicking DOS by exiting CATALOG when we encounter a Track = 0
					break;
				}
				else {
					list.add(new DosFileEntry(this, track, sector, offset));
				}
				offset+= DosFileEntry.FILE_DESCRIPTIVE_ENTRY_LENGTH;
			}
			track = catalogSector[1];
			sector = catalogSector[2];
		}
		return list;
	}
	
	/**
	 * Move the named entries to the front of the catalog, in the order given; the other files
	 * keep their order after them, then deleted entries (kept, so they can still be undeleted),
	 * then empty slots. No file data moves.
	 *
	 * @param namesFirst file names, matched in any case; each must name one file
	 */
	public void reorderCatalog(List<String> namesFirst) throws DiskException {
		final int entryLength = DosFileEntry.FILE_DESCRIPTIVE_ENTRY_LENGTH;
		byte[] vtoc = readVtoc();
		int track = AppleUtil.getUnsignedByte(vtoc[1]);
		int sector = AppleUtil.getUnsignedByte(vtoc[2]);
		Map<Coordinate.TrackAndSectorCoordinate, byte[]> sectors = new LinkedHashMap<>();
		List<int[]> slots = new ArrayList<>();
		while (sector != 0) {
			Coordinate.TrackAndSectorCoordinate address = Coordinate.trackAndSector(track, sector);
			if (sectors.containsKey(address)) {
				throw new DiskCorruptException(this.getFilename(), DiskCorruptException.Kind.RECURSIVE_DIRECTORY_STRUCTURE, address);
			}
			byte[] catalogSector = readSector(track, sector);
			sectors.put(address, catalogSector);
			for (int offset = 0x0b; offset + entryLength <= 0x100; offset += entryLength) {
				slots.add(new int[] { track, sector, offset });
			}
			track = AppleUtil.getUnsignedByte(catalogSector[1]);
			sector = AppleUtil.getUnsignedByte(catalogSector[2]);
		}
		List<byte[]> active = new ArrayList<>();
		List<byte[]> deleted = new ArrayList<>();
		for (int[] slot : slots) {
			byte[] catalogSector = sectors.get(Coordinate.trackAndSector(slot[0], slot[1]));
			byte[] entry = Arrays.copyOfRange(catalogSector, slot[2], slot[2] + entryLength);
			int first = AppleUtil.getUnsignedByte(entry[0]);
			if (first == 0xff) deleted.add(entry);
			else if (first != 0) active.add(entry);
		}
		List<byte[]> ordered = new ArrayList<>();
		for (String name : namesFirst) {
			byte[] match = null;
			for (byte[] entry : active) {
				if (catalogName(entry).equalsIgnoreCase(name.trim())) {
					match = entry;
					break;
				}
			}
			if (match == null) {
				throw new IllegalArgumentException(String.format(
						"'%s' is not in the catalog, or is named twice.", name));
			}
			active.remove(match);
			ordered.add(match);
		}
		ordered.addAll(active);
		ordered.addAll(deleted);
		for (int i = 0; i < slots.size(); i++) {
			int[] slot = slots.get(i);
			byte[] entry = i < ordered.size() ? ordered.get(i) : new byte[entryLength];
			System.arraycopy(entry, 0, sectors.get(Coordinate.trackAndSector(slot[0], slot[1])), slot[2], entryLength);
		}
		for (Map.Entry<Coordinate.TrackAndSectorCoordinate, byte[]> entry : sectors.entrySet()) {
			writeSector(entry.getKey().track(), entry.getKey().sector(), entry.getValue());
		}
	}

	/** A catalog entry's file name: 30 characters from offset 3, high bits off, trailing spaces gone. */
	private static String catalogName(byte[] entry) {
		StringBuilder name = new StringBuilder();
		for (int i = 3; i < 3 + 30; i++) {
			name.append((char) (entry[i] & 0x7f));
		}
		return name.toString().stripTrailing();
	}

	/**
	 * Create a FileEntry.
	 */
	public DosFileEntry createFile() throws DiskFullException {
		byte[] vtoc = readVtoc();
		int track = AppleUtil.getUnsignedByte(vtoc[1]);
		int sector = AppleUtil.getUnsignedByte(vtoc[2]);
		while (sector != 0) { // bug fix: iterate through all catalog _sectors_
			byte[] catalogSector = readSector(track, sector);
			int offset = 0x0b;
			while (offset < 0xff) {	// iterate through all entries
				int value = AppleUtil.getUnsignedByte(catalogSector[offset]);
				if (value == 0 || value == 0xff) {
					DosFileEntry fileEntry = new DosFileEntry(this, track, sector, offset);
					byte[] entry = fileEntry.readFileEntry();
					Arrays.fill(entry, (byte)0);
					fileEntry.writeFileEntry(entry);
					return fileEntry;
				}
				offset+= DosFileEntry.FILE_DESCRIPTIVE_ENTRY_LENGTH;
			}
			track = catalogSector[1];
			sector = catalogSector[2];
		}
		throw new DiskFullException(
				textBundle.get("DosFormatDisk.NoMoreSpaceError") //$NON-NLS-1$
				, this.getFilename());
	}

	/**
	 * Identify if additional directories can be created.  This
	 * may indicate that directories are not available to this
	 * operating system or simply that the disk image is "locked"
	 * to writing.
	 */
	public boolean canCreateDirectories() {
		return false;
	}
	
	/**
	 * Indicates if this disk image can create a file.
	 * If not, the reason may be as simple as it has not been implemented
	 * to something specific about the disk.
	 */
	public boolean canCreateFile() {
		return true;
	}

	/**
	 * Compute the amount of freespace available on the disk.
	 * This algorithm completely ignores tracks and sectors by
	 * running through the entire bitmap stored on the VTOC.
	 * @see com.webcodepro.applecommander.storage.FormattedDisk#getFreeSpace()
	 */
	public int getFreeSpace() {
		return getFreeSectors() * SECTOR_SIZE;
	}
	
	/**
	 * Compute the number of free sectors available on the disk.
	 */
	public int getFreeSectors() {
		byte[] vtoc = readVtoc();
		int freeSectors = 0;
		for (int offset=0x38; offset<0xff; offset++) {
			byte bitmap = vtoc[offset];
			freeSectors+= AppleUtil.getBitCount(bitmap);
		}
		return freeSectors;
	}

	/**
	 * Return the amount of used space in bytes.
	 * @see com.webcodepro.applecommander.storage.FormattedDisk#getUsedSpace()
	 */
	public int getUsedSpace() {
		return getUsedSectors() * SECTOR_SIZE;
	}
	
	/**
	 * Compute the number of used sectors on the disk.
	 */
	public int getUsedSectors() {
		return getTotalSectors() - getFreeSectors();
	}

	/**
	 * Compute the total number of sectors available on the disk.
	 */
	public int getTotalSectors() {
		int tracks = getTracks();
		int sectors = getSectors();
		return tracks * sectors;
	}

	/**
	 * Return the DOS disk name.  Basically, the DISK VOLUME #xxx
	 * that a CATALOG command would show.  Note that Java bytes are
	 * signed, so a little mojo is in order.
	 * @see com.webcodepro.applecommander.storage.FormattedDisk#getDiskName()
	 */
	public String getDiskName() {
		int volumeNumber = AppleUtil.getUnsignedByte(readVtoc()[0x06]);
		return textBundle.format("DosFormatDisk.DiskVolume", volumeNumber); //$NON-NLS-1$
	}

	/**
	 * DOS 3.3 has no volume name, only a volume number from 1 to 254, which CATALOG shows
	 * as DISK VOLUME n. This sets the number kept in the VTOC from the digits of the given
	 * text ("200", or "DISK VOLUME 200").
	 * @throws IllegalArgumentException if there is no number from 1 to 254
	 */
	@Override
	public void setDiskName(String volumeName) {
		String digits = volumeName == null ? "" : volumeName.replaceAll("[^0-9]", "");
		if (digits.isEmpty() || digits.length() > 3) {
			throw new IllegalArgumentException("A DOS 3.3 volume is a number from 1 to 254.");
		}
		setVolumeNumber(Integer.parseInt(digits));
	}

	/** The volume number kept in the VTOC. */
	public int getVolumeNumber() {
		return AppleUtil.getUnsignedByte(readVtoc()[0x06]);
	}

	/**
	 * Set the volume number kept in the VTOC (1 to 254). A disk image without address
	 * fields (.dsk, .do, .po) gets them from the emulator that reads it, and some emulators
	 * use 254 whatever the VTOC says.
	 */
	public void setVolumeNumber(int volumeNumber) {
		if (volumeNumber < 1 || volumeNumber > 254) {
			throw new IllegalArgumentException("A DOS 3.3 volume is a number from 1 to 254.");
		}
		byte[] vtoc = readVtoc();
		vtoc[0x06] = (byte) volumeNumber;
		writeVtoc(vtoc);
	}

	/** Where DOS 3.3 keeps the name of the program it runs at boot (INIT HELLO): track 1, sector 9, at $75. */
	private static final int STARTUP_TRACK = 1, STARTUP_SECTOR = 9, STARTUP_OFFSET = 0x75, STARTUP_LENGTH = 30;

	/**
	 * The name of the program DOS 3.3 runs when this disk boots (the name given to INIT),
	 * when the disk holds a DOS 3.3 image; empty otherwise, as on a disk with no DOS on it.
	 */
	public Optional<String> getStartupProgram() {
		if (getSectors() != 16 || getTracks() < 3 || catalogTrack == STARTUP_TRACK) {
			return Optional.empty();
		}
		byte[] boot = readSector(0, 0);
		if (boot[0] != 0x01) {
			return Optional.empty();
		}
		byte[] sector = readSector(STARTUP_TRACK, STARTUP_SECTOR);
		StringBuilder name = new StringBuilder();
		for (int i = 0; i < STARTUP_LENGTH; i++) {
			int b = AppleUtil.getUnsignedByte(sector[STARTUP_OFFSET + i]);
			if (b < 0xa0 || b == 0xff) {
				return Optional.empty();
			}
			name.append((char) (b & 0x7f));
		}
		String trimmed = name.toString().stripTrailing();
		return trimmed.isEmpty() ? Optional.empty() : Optional.of(trimmed);
	}

	/**
	 * Change the name of the program DOS 3.3 runs at boot. The name is made a valid file name
	 * first; the file need not exist (DOS then shows FILE NOT FOUND at boot).
	 * @throws IllegalStateException if the disk holds no DOS 3.3 image
	 */
	public void setStartupProgram(String filename) {
		if (getStartupProgram().isEmpty()) {
			throw new IllegalStateException("This disk does not hold DOS 3.3, so it runs no program at boot.");
		}
		if (filename == null || filename.isBlank()) {
			throw new IllegalArgumentException("A name is needed.");
		}
		String name = getSuggestedFilename(filename.strip());
		byte[] sector = readSector(STARTUP_TRACK, STARTUP_SECTOR);
		for (int i = 0; i < STARTUP_LENGTH; i++) {
			char c = i < name.length() ? name.charAt(i) : ' ';
			sector[STARTUP_OFFSET + i] = (byte) (c | 0x80);
		}
		writeSector(STARTUP_TRACK, STARTUP_SECTOR, sector);
	}

	/**
	 * Return the VTOC (Volume Table Of Contents).
	 */
	public byte[] readVtoc() {
		return readSector(catalogTrack, VTOC_SECTOR);
	}
	
	/**
	 * Save the VTOC (Volume Table Of Contents) to disk.
	 */
	public void writeVtoc(byte[] vtoc) {
		writeSector(catalogTrack, VTOC_SECTOR, vtoc);
	}

	/**
	 * Get the disk usage iterator.
	 */
	public DiskUsage getDiskUsage() {
		return new DosDiskUsage();
	}

	/**
	 * Get the number of tracks on this disk.
	 */
	public int getTracks() {
		int physicalTracks = device.getGeometry().tracksOnDisk();
		byte[] vtoc = readVtoc();
		int dosTracks = AppleUtil.getUnsignedByte(vtoc[0x34]);
		// Attempting to be sensible in sizing. There are DOS disk images saying they have 40
		// tracks but the image itself is only 35 tracks.
		return Math.min(dosTracks, physicalTracks);
	}

	/**
	 * Get the number of sectors on this disk.
	 */
	public int getSectors() {
		byte[] vtoc = readVtoc();
		return AppleUtil.getUnsignedByte(vtoc[0x35]);
	}

	/**
	 * Get suggested dimensions for display of bitmap. For DOS 3.3, that information
	 * is stored in the VTOC, and that information is fairly important.
	 * @see com.webcodepro.applecommander.storage.FormattedDisk#getBitmapDimensions()
	 */
	public int[] getBitmapDimensions() {
		int tracks = getTracks();
		int sectors = getSectors();
		return new int[] { tracks, sectors };
	}

	/**
	 * Get the length of the bitmap.
	 */
	public int getBitmapLength() {
		return getTotalSectors();
	}

	/**
	 * Get the labels to use in the bitmap.
	 */
	public String[] getBitmapLabels() {
		return new String[] { textBundle.get("DosFormatDisk.Track"), textBundle.get("DosFormatDisk.Sector") }; //$NON-NLS-1$ //$NON-NLS-2$
	}
	
	/**
	 * Get DOS-specific disk information.
	 */
	public List<DiskInformation> getDiskInformation() {
		List<DiskInformation> list = super.getDiskInformation();
		list.add(new DiskInformation(textBundle.get("DosFormatDisk.TotalSectors"), getTotalSectors())); //$NON-NLS-1$
		list.add(new DiskInformation(textBundle.get("DosFormatDisk.FreeSectors"), getFreeSectors())); //$NON-NLS-1$
		list.add(new DiskInformation(textBundle.get("DosFormatDisk.UsedSectors"), getUsedSectors())); //$NON-NLS-1$
		list.add(new DiskInformation(textBundle.get("DosFormatDisk.TracksOnDisk"), getTracks())); //$NON-NLS-1$
		list.add(new DiskInformation(textBundle.get("DosFormatDisk.SectorsOnDisk"), getSectors())); //$NON-NLS-1$
        getStartupProgram().ifPresent(name -> list.add(new DiskInformation("Startup Program", name)));
        if (catalogTrack != CATALOG_TRACK) {
            list.add(new DiskInformation("Catalog Track (non-standard)", catalogTrack));
        }
		return list;
	}

	/**
	 * Get the standard file column header information.
	 * This default implementation is intended only for standard mode.
	 */
	public List<FileColumnHeader> getFileColumnHeaders(int displayMode) {
		List<FileColumnHeader> list = new ArrayList<>();
		switch (displayMode) {
			case FILE_DISPLAY_NATIVE:
				list.add(new FileColumnHeader(" ", 1, FileColumnHeader.ALIGN_CENTER, "locked"));
				list.add(new FileColumnHeader(textBundle.get("DosFormatDisk.Type"), 1,
                        FileColumnHeader.ALIGN_CENTER, "type"));
				list.add(new FileColumnHeader(textBundle.get("DosFormatDisk.SizeInSectors"), 3,
                        FileColumnHeader.ALIGN_RIGHT, "sectors"));
				list.add(new FileColumnHeader(textBundle.get("Name"), 30,
                        FileColumnHeader.ALIGN_LEFT, "name"));
				break;
			case FILE_DISPLAY_DETAIL:
				list.add(new FileColumnHeader(" ", 1, FileColumnHeader.ALIGN_CENTER, "locked"));
				list.add(new FileColumnHeader(textBundle.get("DosFormatDisk.Type"), 1,
                        FileColumnHeader.ALIGN_CENTER, "type"));
				list.add(new FileColumnHeader(textBundle.get("Name"), 30,
                        FileColumnHeader.ALIGN_LEFT, "name"));
				list.add(new FileColumnHeader(textBundle.get("SizeInBytes"), 6,
                        FileColumnHeader.ALIGN_RIGHT, "size"));
				list.add(new FileColumnHeader(textBundle.get("DosFormatDisk.SizeInSectors"), 3,
                        FileColumnHeader.ALIGN_RIGHT, "sectors"));
				list.add(new FileColumnHeader(textBundle.get("DeletedQ"), 7,
                        FileColumnHeader.ALIGN_CENTER, "deleted"));
				list.add(new FileColumnHeader(textBundle.get("DosFormatDisk.TrackAndSectorList"), 7,
                        FileColumnHeader.ALIGN_CENTER, "trackAndSectorList"));
				list.add(new FileColumnHeader(textBundle.get("DosFormatDisk.FileAddress"), 7,
                        FileColumnHeader.ALIGN_RIGHT, "address"));
				break;
			default:	// FILE_DISPLAY_STANDARD
				list.addAll(super.getFileColumnHeaders(displayMode));
				break;
		}
		return list;
	}

	/**
	 * Indicates if this disk format supports "deleted" files.
	 */
	public boolean supportsDeletedFiles() {
		return true;
	}

	/**
	 * Indicates if this disk image can read data from a file.
	 */
	public boolean canReadFileData() {
		return true;
	}
	
	/**
	 * Indicates if this disk image can write data to a file.
	 */
	public boolean canWriteFileData() {
		return true;
	}
	
	/**
	 * Identify if this disk format as not capable of having directories.
	 * @see com.webcodepro.applecommander.storage.FormattedDisk#canHaveDirectories()
	 */
	public boolean canHaveDirectories() {
		return false;
	}
	
	/**
	 * Indicates if this disk image can delete a file.
	 */
	public boolean canDeleteFile() {
		return true;
	}

	/**
	 * Get the data associated with the specified FileEntry.
	 */
	public byte[] getFileData(FileEntry fileEntry) {
		if ( !(fileEntry instanceof DosFileEntry)) {
			throw new IllegalArgumentException(textBundle.get("DosFormatDisk.InvalidFileEntryError")); //$NON-NLS-1$
		}
		DosFileEntry dosEntry = (DosFileEntry) fileEntry;
		if (dosEntry.isDeleted()) {
			// track for T/S is whacked; we don't know if the old byte is valid or not, so not trying
			return new byte[0];
		}
		// Size is calculated by sectors used - not actual size - as size varies
		// on filetype, etc.
		int sectorsRemaining = dosEntry.getSectorsUsed();
		byte[] fileData = null;
		if (sectorsRemaining > 0) {
			fileData = new byte[(dosEntry.getSectorsUsed()-1) * SECTOR_SIZE];
		} else {
			fileData = new byte[0];
			// don't need to load it - also bypass potential issues
			return fileData;
		}
		int track = dosEntry.getTrack();
		int sector = dosEntry.getSector();
		int offset = 0;
		while (track != 0 && sectorsRemaining > 0) {
			byte[] trackSectorList = readSector(track, sector);
			sectorsRemaining--;
			track = AppleUtil.getUnsignedByte(trackSectorList[0x01]);
			sector = AppleUtil.getUnsignedByte(trackSectorList[0x02]);
			for (int i=0x0c; i<0x100 && sectorsRemaining > 0; i+=2) {
				int t = AppleUtil.getUnsignedByte(trackSectorList[i]);
				if (t == 0) break;
				int s = AppleUtil.getUnsignedByte(trackSectorList[i+1]);
				byte[] sectorData = readSector(t,s);
				System.arraycopy(sectorData, 0, fileData, offset, sectorData.length);
				offset+= sectorData.length;
				sectorsRemaining--;		// only count the number of sectors DOS says it's using?
			}
		}
		return fileData;
	}

	/**
	 * Writes the raw bytes into the file.  This bypasses any special formatting
	 * of the data (such as prepending the data with a length and/or an address).
	 * Typically, the FileEntry.setFileData method should be used. 
	 */
	public void setFileData(FileEntry fileEntry, byte[] fileData) throws DiskFullException {
		setFileData((DosFileEntry)fileEntry, fileData);
	}
	
	/**
	 * Set the data associated with the specified DosFileEntry into sectors
	 * on the disk.
	 */
	protected void setFileData(DosFileEntry fileEntry, byte[] data) throws DiskFullException {
		// compute free space and see if the data will fit!
		int numberOfDataSectors = (data.length + SECTOR_SIZE - 1) / SECTOR_SIZE;
		int numberOfSectors = numberOfDataSectors + 
			(numberOfDataSectors + TRACK_SECTOR_PAIRS - 1) / TRACK_SECTOR_PAIRS;
		if (numberOfSectors > getFreeSectors() + fileEntry.getSectorsUsed()) {
			throw new DiskFullException(
					textBundle.format("DosFormatDisk.NotEnoughSectorsError", //$NON-NLS-1$
					numberOfSectors, getFreeSectors())
					, this.getFilename());
		}
		// free "old" data and just rewrite stuff...
		freeSectors(fileEntry);
		byte[] vtoc = readVtoc();
		int track = fileEntry.getTrack();
		int sector = fileEntry.getSector();
		if (track == 0 || track == 255) {
			track = 1;
			sector = 0;
			while (true) {
				if (isSectorFree(track,sector,vtoc)) {
					break;
				}
				sector++;
				if (sector >= getSectors()) {
					track++;
					sector = 0;
				}
			}
			fileEntry.setTrack(track);
			fileEntry.setSector(sector);
		}
		setSectorUsed(track, sector, vtoc);
		byte[] trackSectorList = new byte[SECTOR_SIZE];
		int offset = 0;
		int trackSectorOffset = 0x0c;
		int totalSectors = 0;
		int dataSectorCount = 0;
		int t=1;	// initial search for space
		int s=0;
		while (offset < data.length) {
			// locate next free sector
			while (true) {
				if (isSectorFree(t,s,vtoc)) {
					break;
				}
				s++;
				if (s >= getSectors()) {
					t++;
					s = 0;
				}
			}
			setSectorUsed(t,s,vtoc);
			if (trackSectorOffset >= 0x100) {
				// filled up the first track/sector list - save it
				trackSectorList[0x01] = (byte) t;
				trackSectorList[0x02] = (byte) s;
				writeSector(track, sector, trackSectorList);
				trackSectorList = new byte[SECTOR_SIZE];
				AppleUtil.setWordValue(trackSectorList, 0x05, dataSectorCount);
				trackSectorOffset = 0x0c;
				track = t;
				sector = s;
			} else {
				// write out a data sector
				trackSectorList[trackSectorOffset] = (byte) t;
				trackSectorList[trackSectorOffset+1] = (byte) s;
				trackSectorOffset+= 2;
				byte[] sectorData = new byte[SECTOR_SIZE];
				int length = Math.min(SECTOR_SIZE, data.length - offset);
				System.arraycopy(data, offset, sectorData, 0, length);
				writeSector(t,s,sectorData);
				offset+= SECTOR_SIZE;
				dataSectorCount++;
			}
			totalSectors++;
		}
		writeSector(track, sector, trackSectorList);	// last T/S list
		totalSectors++;
		fileEntry.setSectorsUsed(totalSectors);
		writeVtoc(vtoc);
	}
	
	/**
	 * Free sectors used by a DosFileEntry.
	 */
	protected void freeSectors(DosFileEntry dosFileEntry) {
		byte[] vtoc = readVtoc();
		int track = dosFileEntry.getTrack();
		if (track == 255) return;
		int sector = dosFileEntry.getSector();
		while (track != 0) {
			setSectorFree(track,sector,vtoc);
			byte[] trackSectorList = readSector(track, sector);
			track = AppleUtil.getUnsignedByte(trackSectorList[0x01]);
			sector = AppleUtil.getUnsignedByte(trackSectorList[0x02]);
			for (int i=0x0c; i<0x100; i+=2) {
				int t = AppleUtil.getUnsignedByte(trackSectorList[i]);
				if (t == 0) break;
				int s = AppleUtil.getUnsignedByte(trackSectorList[i+1]);
				setSectorFree(t,s,vtoc);
			}
		}
		writeVtoc(vtoc);
	}

	/**
	 * Format the disk as DOS 3.3.
	 * @see com.webcodepro.applecommander.storage.FormattedDisk#format()
	 */
	public void format() {
		device.format();
		writeSector(0, 0, getBootCode());
		// create catalog sectors
        final int tracksPerDisk = device.getGeometry().tracksOnDisk();
        final int sectorsPerTrack = device.getGeometry().sectorsPerTrack();
        final int firstCatalogSector = sectorsPerTrack-1;
		byte[] data = new byte[SECTOR_SIZE];
		for (int sector=firstCatalogSector; sector > 0; sector--) {
			if (sector > 1) {
				data[0x01] = (byte)catalogTrack;
				data[0x02] = (byte)(sector-1);
			} else {
				data[0x01] = 0;
				data[0x02] = 0;
			}
			writeSector(catalogTrack, sector, data);
		}
		// create VTOC
		data[0x01] = (byte)catalogTrack;        // track# of first catalog sector
		data[0x02] = (byte)firstCatalogSector;  // sector# of first catalog sector
		data[0x03] = 3;				            // DOS 3.3 formatted
		data[0x06] = (byte)254;	                // DISK VOLUME#
		data[0x27] = TRACK_SECTOR_PAIRS;        // maximum # of T/S pairs in a sector
		data[0x30] = (byte)(catalogTrack+1);    // last track where sectors allocated
		data[0x31] = 1;				            // direction of allocation
		data[0x34] = (byte)tracksPerDisk;	    // tracks per disk
		data[0x35] = (byte)sectorsPerTrack;     // sectors per track
		data[0x37] = 1;				            // 36/37 are # of bytes per sector
		for (int track=0; track<tracksPerDisk; track++) {
			for (int sector=0; sector<sectorsPerTrack; sector++) {
				if (track == 0 || track == catalogTrack) {
					setSectorUsed(track, sector, data);
				} else {
					setSectorFree(track, sector, data);
				}
			}
		}
		writeVtoc(data);
	}

	/**
	 * Indicates if a specific track/sector is free.
	 */
	public boolean isSectorFree(int track, int sector, byte[] vtoc) {
		checkRange(track, sector);
		byte byt = vtoc[getFreeMapByte(track, sector)];
		return AppleUtil.isBitSet(byt, getFreeMapBit(sector));
	}
	
	/**
	 * Indicates if a specific track/sector is used.
	 */
	public boolean isSectorUsed(int track, int sector, byte[] vtoc) {
		return !isSectorFree(track, sector, vtoc);
	}
	
	/**
	 * Sets the track/sector indicator to free.
	 */
	public void setSectorFree(int track, int sector, byte[] vtoc) {
		checkRange(track, sector);
		int offset = getFreeMapByte(track, sector);
		byte byt = vtoc[offset];
		byt = AppleUtil.setBit(byt, getFreeMapBit(sector));
		vtoc[offset] = byt;
	}

	/**
	 * Sets the track/sector indicator to used.
	 */
	public void setSectorUsed(int track, int sector, byte[] vtoc) {
		checkRange(track, sector);
		int offset = getFreeMapByte(track, sector);
		byte byt = vtoc[offset];
		byt = AppleUtil.clearBit(byt, getFreeMapBit(sector));
		vtoc[offset] = byt;
	}
	
	/**
	 * Compute the VTOC byte for the T/S map.
	 */
	protected int getFreeMapByte(int track, int sector) {
		int trackOffset = track * 4;
		int sectorOffset = (device.getGeometry().sectorsPerTrack() - sector - 1) >> 3;
		return 0x38 + trackOffset + sectorOffset;
	}
	
	/**
	 * Compute the VTOC bit for the T/S map.
	 */
	protected int getFreeMapBit(int sector) {
		int bit = sector & 0x7;
		return bit;
	}
	
	/**
	 * Validate track/sector range.  This just validates the
	 * maximum values allowable for track and sector. 
	 */
	protected void checkRange(int track, int sector) {
		if (track > 50 || sector > 32) {
			throw new IllegalArgumentException(
				textBundle.format("DosFormatDisk.InvalidTrackAndSectorCombinationError", //$NON-NLS-1$
				track, sector));
		}
	}

	/**
	 * Returns the logical disk number.  Returns a 0 to indicate no numbering.
	 */
	public int getLogicalDiskNumber() {
		return 0;
	}

	/**
	 * Returns a valid filename for the given filename.  DOS 3.3
	 * pretty much allows anything - so it is cut to 30 characters
	 * and trimmed (trailing whitespace may cause confusion).
	 */
	public String getSuggestedFilename(String filename) {
        if (filename.charAt(0) < '@') {
            filename = "A" + filename;
        }
		int len = Math.min(filename.length(), 30);
		return filename.toUpperCase().substring(0, len).trim();
	}

	/**
	 * Returns a valid filetype for the given filename.  The most simple
	 * format will just assume a filetype of binary.  This method is
	 * available for the interface to make an intelligent first guess
	 * as to the filetype.
	 */
	public String getSuggestedFiletype(String filename) {
		String filetype = "B"; //$NON-NLS-1$
		int pos = filename.lastIndexOf("."); //$NON-NLS-1$
		if (pos > 0) {
			String what = filename.substring(pos+1);
			if ("txt".equalsIgnoreCase(what)) { //$NON-NLS-1$
				filetype = "T"; //$NON-NLS-1$
			}
		}
		return filetype;
	}

	/**
	 * Returns a list of possible file types.  Since the filetype is
	 * specific to each operating system, a simple String is used.
	 */
	public String[] getFiletypes() {
		return FILE_TYPES;
	}

	/**
	 * Indicates if this filetype requires an address component.
	 * For DOS, only the Binary type needs an address.
	 */
	public boolean needsAddress(String filetype) {
		return "B".equals(filetype); //$NON-NLS-1$
	}

	/**
	 * Indicates if this FormattedDisk supports a disk map.
	 */	
	public boolean supportsDiskMap() {
		return true;
	}

	/**
	 * Create a new DirectoryEntry.
	 * @see com.webcodepro.applecommander.storage.DirectoryEntry#createDirectory(String)
	 */
	public DirectoryEntry createDirectory(String name) {
		throw new UnsupportedOperationException(textBundle.get("DirectoryCreationNotSupported")); //$NON-NLS-1$
	}

    /**
     * Gives an indication on how this disk's geometry should be handled.
     */
    public DiskGeometry getDiskGeometry() {
        return DiskGeometry.TRACK_SECTOR;
    }

    byte[] readSector(int track, int sector) {
        return device.readSector(track, sector).asBytes();
    }
    void writeSector(int track, int sector, byte[] data) {
        device.writeSector(track, sector, DataBuffer.wrap(data));
    }

	/**
	 * Provides conversation from a given ProDOS file type since as it is common across
	 * many archiving tools.
	 */
	@Override
	public String toNativeFiletype(String prodosFiletype) {
		if (FILE_TYPE_MAPPING.containsKey(prodosFiletype)) {
			// This is really a DOS file type. Pass it back.
			return prodosFiletype;
		}
		return FILE_TYPE_MAPPING.entrySet()
				.stream()
				.filter(e -> e.getValue().equals(prodosFiletype))
				.map(Map.Entry::getKey)
				.findFirst()
				.orElse("B");
	}
	/**
	 * Provides conversation to a given ProDOS file type since as it is common across
	 * many archiving tools.
	 */
	@Override
	public String toProdosFiletype(String nativeFiletype) {
		return FILE_TYPE_MAPPING.getOrDefault(nativeFiletype, "BIN");
	}
}
