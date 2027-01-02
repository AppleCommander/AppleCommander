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
package com.webcodepro.applecommander.ui.swt.util;

import org.eclipse.swt.SWT;

/**
 * Keyboard shortcut helpers that follow the platform convention: SWT.MOD1 is
 * Ctrl on Windows and Linux and Command on macOS.
 */
public final class ShortcutKeys {
	private ShortcutKeys() {
		// static helpers only
	}

	/**
	 * Indicates if the platform shortcut modifier is held.
	 */
	public static boolean isShortcutHeld(int stateMask) {
		return (stateMask & SWT.MOD1) != 0;
	}

	/**
	 * Returns the upper-case letter of a letter key pressed with the platform
	 * shortcut modifier, or 0 when the modifier is not held or the key is not
	 * a letter. SWT reports letter keys as their lower-case character in
	 * keyCode on every platform, while event.character is a control character
	 * only for Ctrl on some platforms, so keyCode is what is compared.
	 */
	public static char shortcutLetter(int stateMask, int keyCode) {
		if (!isShortcutHeld(stateMask)) {
			return 0;
		}
		if (keyCode >= 'a' && keyCode <= 'z') {
			return (char) (keyCode - 'a' + 'A');
		}
		return 0;
	}
}
