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
package org.applecommander.javafx.content.view;

import org.applecommander.util.Range;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/// A BASIC line colors its keywords, strings and separators; the text itself is unchanged.
public class TextBuilderColorTest {
    @Test
    public void basicLineIsColoredByKind() {
        NavigableTextView.TextBuilder builder = new NavigableTextView.TextBuilder();
        BASICView.BASICEventHandler handler = new BASICView.BASICEventHandler(builder, false);
        handler.token("PRINT ");
        handler.string("\"HI\"");
        handler.syntax(":");
        handler.token(" END");
        handler.endOfLine();
        assertEquals("PRINT \"HI\": END\n", builder.getText());
        assertEquals(List.of(NavigableTextView.TextKind.KEYWORD, NavigableTextView.TextKind.STRING,
                NavigableTextView.TextKind.SEPARATOR, NavigableTextView.TextKind.KEYWORD),
                List.copyOf(builder.getColoredRanges().values()));
        Range string = builder.getColoredRanges().keySet().stream().skip(1).findFirst().orElseThrow();
        assertEquals("\"HI\"", builder.getText().substring(string.first(), string.last() + 1));
    }
}
