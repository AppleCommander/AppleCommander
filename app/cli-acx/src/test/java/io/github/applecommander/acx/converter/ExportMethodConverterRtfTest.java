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
package io.github.applecommander.acx.converter;

import com.webcodepro.applecommander.storage.filters.AppleWorksGSRtfFileFilter;
import com.webcodepro.applecommander.storage.filters.TeachRtfFileFilter;
import io.github.applecommander.acx.ExportMethod;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ExportMethodConverterRtfTest {
    private final ExportMethodConverter converter = new ExportMethodConverter();

    @Test
    public void rtfMethods() {
        assertEquals(ExportMethod.APPLEWORKS_GS_RTF, converter.convert("awgs-rtf"));
        assertEquals(ExportMethod.APPLEWORKS_GS_RTF, converter.convert("gwp-rtf"));
        assertEquals(ExportMethod.TEACH_RTF, converter.convert("teach-rtf"));
        assertInstanceOf(AppleWorksGSRtfFileFilter.class, ExportMethod.APPLEWORKS_GS_RTF.create(null));
        assertInstanceOf(TeachRtfFileFilter.class, ExportMethod.TEACH_RTF.create(null));
    }
}