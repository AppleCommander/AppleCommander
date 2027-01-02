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

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.DiskFileStoreAdapter;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.filestore.FileEntry;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/// The picture view is offered for files that export as a picture, and only for them.
public class PictureViewTest {
    @Test
    public void hiresPictureIsAPictureAndTextIsNot() throws Exception {
        ProdosFormatDisk disk = ProdosFormatDisk.create("pictures.po", "PICTURES",
                new ProdosOrderedBlockDevice(DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "pictures").get(),
                        BlockDevice.STANDARD_BLOCK_SIZE))[0];
        byte[] screen = new byte[8192];
        for (int i = 0; i < screen.length; i += 2) screen[i] = 0x2a;     // a pattern of colored stripes
        add(disk, "SCREEN", 0x06, 0x2000, screen);
        add(disk, "NOTE", 0x04, 0x0000, "NOT A PICTURE\r".getBytes());

        Map<String, FileEntry> files = new DiskFileStoreAdapter(disk).getRootDirectory().getFiles().stream()
                .collect(Collectors.toMap(FileEntry::getName, f -> f));
        byte[] picture = PictureView.pictureOf(files.get("SCREEN")).orElseThrow();
        assertTrue(PictureView.isImage(picture));
        assertTrue(PictureView.pictureOf(files.get("NOTE")).isEmpty());
    }

    @Test
    public void onlyImageBytesCount() {
        assertTrue(PictureView.isImage(new byte[] { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10 }));
        assertFalse(PictureView.isImage("$000300  A9 C1".getBytes()));
        assertFalse(PictureView.isImage(new byte[0]));
        assertFalse(PictureView.isImage(null));
    }

    private static void add(ProdosFormatDisk disk, String name, int type, int aux, byte[] data) throws Exception {
        ProdosFileEntry entry = disk.createFile();
        entry.setFilename(name);
        entry.setFiletype(type);
        entry.setAuxiliaryType(aux);
        entry.setFileData(data);
    }
}
