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

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The font choice is a pure function of the installed font names, so it is
 * tested without a display.
 */
public class MonospaceFontTest {
	@Test
	public void windowsPicksConsolas() {
		assertEquals("Consolas", MonospaceFont.choose(
			List.of("Arial", "Courier New", "Consolas", "Segoe UI", "Courier"), "win32"));
	}

	@Test
	public void macPicksMenlo() {
		assertEquals("Menlo", MonospaceFont.choose(
			List.of("Helvetica", "Courier", "Menlo", "Courier New"), "cocoa"));
	}

	@Test
	public void linuxPicksDejaVuSansMono() {
		assertEquals("DejaVu Sans Mono", MonospaceFont.choose(
			List.of("DejaVu Sans", "Liberation Mono", "DejaVu Sans Mono", "DejaVu Serif"), "gtk"));
	}

	@Test
	public void namesMatchWithoutRegardToCase() {
		assertEquals("Liberation Mono", MonospaceFont.choose(List.of("liberation mono"), "gtk"));
	}

	@Test
	public void olderSystemsStillGetCourier() {
		assertEquals("Courier New", MonospaceFont.choose(List.of("Arial", "Courier New"), "win32"));
		assertEquals("Courier", MonospaceFont.choose(List.of("Times", "Courier"), "cocoa"));
	}

	@Test
	public void nothingKnownFallsBackToThePlatformGenericName() {
		assertEquals("Monospace", MonospaceFont.choose(List.of("Cantarell"), "gtk"));
		assertEquals("Courier", MonospaceFont.choose(List.of(), "win32"));
	}
}
