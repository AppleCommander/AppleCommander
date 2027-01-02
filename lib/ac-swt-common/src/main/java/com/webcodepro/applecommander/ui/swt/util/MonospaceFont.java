/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2002-2026 by Robert Greene and others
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
package com.webcodepro.applecommander.ui.swt.util;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.widgets.Display;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Picks a fixed-width font that is installed on this computer, for the
 * file viewers.  Asking for "Courier" by name only works where a font of
 * that name exists; elsewhere the system substitutes a proportional font
 * and listings no longer line up.
 */
public final class MonospaceFont {
	/** Fixed-width fonts to look for, best first. */
	public static final List<String> PREFERRED = List.of(
		"Consolas",			// Windows
		"Menlo",			// macOS
		"SF Mono",			// macOS
		"DejaVu Sans Mono",	// most Linux distributions
		"Liberation Mono",	// Fedora, Red Hat
		"Noto Sans Mono",
		"Ubuntu Mono",
		"Courier New",
		"Courier");

	private static volatile String cachedName;

	private MonospaceFont() {
	}

	/**
	 * Choose a font name from the installed font names.  Names are compared
	 * without regard to case; the returned name is the one from
	 * {@link #PREFERRED}.  When none is installed, the platform's generic
	 * name is returned: "Monospace" on GTK, which fontconfig always
	 * resolves to a fixed-width font, and "Courier" elsewhere.
	 */
	public static String choose(Collection<String> installedNames, String platform) {
		Set<String> installed = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		installed.addAll(installedNames);
		for (String name : PREFERRED) {
			if (installed.contains(name)) {
				return name;
			}
		}
		return "gtk".equals(platform) ? "Monospace" : "Courier";
	}

	/** The fixed-width font name for this display, looked up once. */
	public static String name(Display display) {
		String name = cachedName;
		if (name == null) {
			Set<String> installed = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
			for (boolean scalable : new boolean[] { true, false }) {
				for (FontData data : display.getFontList(null, scalable)) {
					installed.add(data.getName());
				}
			}
			name = choose(installed, SWT.getPlatform().toLowerCase(Locale.ROOT));
			cachedName = name;
		}
		return name;
	}

	/** Create a fixed-width font of the given size; the caller disposes it. */
	public static Font create(Display display, int size) {
		return new Font(display, name(display), size, SWT.NORMAL);
	}
}
