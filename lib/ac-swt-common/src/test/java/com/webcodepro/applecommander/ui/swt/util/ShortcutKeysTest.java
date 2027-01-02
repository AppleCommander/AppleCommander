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
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ShortcutKeysTest {
    @Test
    public void letterWithShortcutModifier() {
        assertEquals('O', ShortcutKeys.shortcutLetter(SWT.MOD1, 'o'));
        assertEquals('S', ShortcutKeys.shortcutLetter(SWT.MOD1 | SWT.SHIFT, 's'));
        assertEquals('A', ShortcutKeys.shortcutLetter(SWT.MOD1, 'a'));
        assertEquals('Z', ShortcutKeys.shortcutLetter(SWT.MOD1, 'z'));
    }

    @Test
    public void letterWithoutShortcutModifier() {
        assertEquals(0, ShortcutKeys.shortcutLetter(0, 'o'));
        assertEquals(0, ShortcutKeys.shortcutLetter(SWT.SHIFT, 's'));
        assertEquals(0, ShortcutKeys.shortcutLetter(SWT.ALT, 'e'));
    }

    @Test
    public void nonLetterKeys() {
        assertEquals(0, ShortcutKeys.shortcutLetter(SWT.MOD1, SWT.F2));
        assertEquals(0, ShortcutKeys.shortcutLetter(SWT.MOD1, '1'));
        // A raw control character is not what SWT reports in keyCode.
        assertEquals(0, ShortcutKeys.shortcutLetter(SWT.MOD1, 0x0f));
    }

    @Test
    public void shortcutHeld() {
        assertTrue(ShortcutKeys.isShortcutHeld(SWT.MOD1));
        assertTrue(ShortcutKeys.isShortcutHeld(SWT.MOD1 | SWT.SHIFT));
        assertFalse(ShortcutKeys.isShortcutHeld(SWT.SHIFT | SWT.ALT));
    }
}
