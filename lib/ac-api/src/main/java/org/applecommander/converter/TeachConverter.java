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
package org.applecommander.converter;

import org.applecommander.filestore.FileEntry;
import org.applecommander.resource.*;
import org.applecommander.util.AppleCharacterSet;
import org.applecommander.util.DataBuffer;

public class TeachConverter implements WordProcessorConverter {
    private final DataBuffer dataFork;
    private final TEFormat format;

    public TeachConverter(FileEntry fileEntry) {
        this.dataFork = fileEntry.getDataFork();
        ResourceFork resourceFork = ResourceFork.read(fileEntry);
        this.format = resourceFork.find(0x8012, 0x00000001, TEFormat::new).orElse(null);
    }

    /// Convert the document using the given event handler callback.
    @Override
    public void convert(EventHandler handler) {
        handler.name("Teach");

        // Just in case we don't have the format information
        if (format == null) {
            handler.text(AppleCharacterSet.forIIGSText(dataFork));
            return;
        }

        TERuler ruler = format.theRulerList().getFirst();
        switch (ruler.getJustification()) {
            case LEFT -> handler.control(Control.ALIGN_LEFT);
            case CENTER -> handler.control(Control.ALIGN_CENTER);
            case RIGHT -> handler.control(Control.ALIGN_RIGHT);
            case FULL -> handler.control(Control.ALIGN_JUSTIFY);
        }

        int pos = 0;
        for (StyleItem styleItem : format.theStyles()) {
            int n = styleItem.offset() / TEStyle.SIZE;
            TEStyle style = format.theStyleList().get(n);
            FontID font = style.fontID();
            handler.control(font.isBold() ? Control.BEGIN_BOLD : Control.END_BOLD);
            handler.control(font.isItalic() ? Control.BEGIN_ITALIC : Control.END_ITALIC);
            handler.control(font.isUnderline() ? Control.BEGIN_UNDERLINE : Control.END_UNDERLINE);
            handler.font(font.getFamily());
            handler.control(Control.FONT_SIZE, font.getSize());
            int end = Math.min(pos + styleItem.length(), dataFork.limit());
            handler.text(AppleCharacterSet.forIIGSText(dataFork.slice(pos, end-pos)));
            pos = end;
        }
    }
}
