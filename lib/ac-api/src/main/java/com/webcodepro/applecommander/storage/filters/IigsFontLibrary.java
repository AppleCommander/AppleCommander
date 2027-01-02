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

import com.webcodepro.applecommander.storage.FormattedDisk;
import com.webcodepro.applecommander.storage.filters.IigsFontFileFilter.IigsFont;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.util.filestreamer.FileStreamer;
import com.webcodepro.applecommander.util.filestreamer.TypeOfFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * A set of QuickDraw II bitmap fonts that drawings can be shown with, filled from font files
 * the caller supplies (the IIgs fonts are not part of the documents that name them).
 * <p>
 * A lookup asks for a family, a point size and a style (bit 0 bold, 1 italic, 2 underline,
 * 3 outline, 4 shadow). Only a font of that family and exactly that size matches; fonts are
 * not scaled. Among those, the one whose own style is the largest part of the requested style
 * wins (a stored bold font for bold text, else the plain one); the caller draws the rest of the
 * style itself.
 */
public class IigsFontLibrary {
	private final List<IigsFont> fonts = new ArrayList<>();

	/**
	 * Adds the font in a font file.
	 * @return false, adding nothing, when the bytes do not read as a QuickDraw II font
	 */
	public boolean add(byte[] fontFile) {
		IigsFont font = IigsFontFileFilter.readOrNull(fontFile);
		if (font == null) {
			return false;
		}
		fonts.add(font);
		return true;
	}

	/**
	 * Adds every font file on a disk: ProDOS type $C8, auxiliary type $0000, in any folder.
	 * @return how many fonts were added
	 */
	public int addAll(FormattedDisk disk) {
		int before = fonts.size();
		FileStreamer.forDisks(disk)
				.ignoreErrors(true)
				.includeTypeOfFile(TypeOfFile.FILE)
				.stream()
				.filter(tuple -> tuple.fileEntry instanceof ProdosFileEntry entry
						&& entry.getFiletypeByte() == 0xc8 && entry.getAuxiliaryType() == 0)
				.forEach(tuple -> add(tuple.fileEntry.getFileData()));
		return fonts.size() - before;
	}

	public int size() {
		return fonts.size();
	}

	/** The font for a family number, point size and style, if the library has that size. */
	public Optional<IigsFont> find(int family, int size, int style) {
		return find(font -> font.family() == family, size, style);
	}

	/** The font for a family name (case ignored), point size and style. */
	public Optional<IigsFont> find(String name, int size, int style) {
		return find(font -> font.name().equalsIgnoreCase(name), size, style);
	}

	private Optional<IigsFont> find(Predicate<IigsFont> family, int size, int style) {
		IigsFont best = null;
		for (IigsFont font : fonts) {
			if (!family.test(font) || font.size() != size || (font.style() & ~style) != 0) {
				continue;
			}
			if (best == null || Integer.bitCount(font.style()) > Integer.bitCount(best.style())) {
				best = font;
			}
		}
		return Optional.ofNullable(best);
	}
}
