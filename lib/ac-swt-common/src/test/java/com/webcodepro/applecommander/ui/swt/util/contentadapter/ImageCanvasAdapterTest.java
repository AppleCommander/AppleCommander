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
package com.webcodepro.applecommander.ui.swt.util.contentadapter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ImageCanvasAdapterTest {
    @Test
    public void scaleKeepsFractionAt300Dpi() {
        // 280 pixels at 96 per inch is 2.917 inches, or 875 dots at 300 dpi.
        assertEquals(875, ImageCanvasAdapter.scaleToPrinter(280, 300));
    }

    @Test
    public void scaleBelowScreenResolutionIsNotZero() {
        assertEquals(210, ImageCanvasAdapter.scaleToPrinter(280, 72));
    }

    @Test
    public void scaleAtScreenResolutionIsUnchanged() {
        assertEquals(280, ImageCanvasAdapter.scaleToPrinter(280, 96));
        assertEquals(1120, ImageCanvasAdapter.scaleToPrinter(280, 384));
    }
}
