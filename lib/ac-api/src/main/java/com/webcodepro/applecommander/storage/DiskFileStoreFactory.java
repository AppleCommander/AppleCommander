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
package com.webcodepro.applecommander.storage;

import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.gutenberg.GutenbergFormatDisk;
import com.webcodepro.applecommander.storage.os.nakedos.NakedosFormatDisk;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.rdos.RdosFormatDisk;
import org.applecommander.filestore.FileStoreFactory;

/**
 * The DiskFileStoreFactory is a shim that maps the FormattedDisk discovery
 * mechanism to the FileStoreFactory discovery. This is intended to be a short-term
 * component.
 */
public class DiskFileStoreFactory implements FileStoreFactory {
    @Override
    public String getName() {
        return "FormattedDisk shim";
    }

    @Override
    public void inspect(Context ctx) {
        DiskFactory.Context context = Disks.inspect(ctx.source);
        // HACK - Let's TOSS OUT the older interfaces as they get replaced.
        context.disks.removeIf(GutenbergFormatDisk.class::isInstance);
        context.disks.removeIf(RdosFormatDisk.class::isInstance);
        context.disks.removeIf(PascalFormatDisk.class::isInstance);
        context.disks.removeIf(NakedosFormatDisk.class::isInstance);
        context.disks.removeIf(DosFormatDisk.class::isInstance);
        //
        context.disks.forEach(disk -> {
            ctx.fileStores.add(new DiskFileStoreAdapter(disk));
        });
    }
}
