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

import com.webcodepro.applecommander.storage.FileFilter;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import org.applecommander.filestore.FileEntry;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.content.FileContentView;
import org.applecommander.javafx.content.FileContentWindow;

import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.Optional;

/// Shows a file as the picture its suggested filter draws (hi-res, super hi-res, Print Shop
/// graphics, icons and the rest), the same picture the export and the SWT viewer give.
/// Offered only for files whose filter exports a picture; see [#pictureOf(FileEntry)].
public class PictureView implements FileContentView {
    private static final int MAX_ZOOM = 8;

    private final FileContentWindow parent;
    private final Image image;
    private final ImageView imageView;
    private final ScrollPane scrollPane;
    private final HBox toolBar;
    private int zoom;

    /// The file as a picture: the bytes its suggested filter produces, when that filter
    /// exports a picture (PNG, GIF, JPEG or BMP) and the file draws as one. Empty for any other
    /// file, and for a picture file too damaged to draw (its filter then gives the bytes).
    /// Only files on disk images carry a suggested filter.
    public static Optional<byte[]> pictureOf(FileEntry fileEntry) {
        return fileEntry.get(com.webcodepro.applecommander.storage.FileEntry.class).flatMap(entry -> {
            try {
                FileFilter filter = entry.getSuggestedFilter();
                String name = filter.getSuggestedFileName(entry).toLowerCase(Locale.ROOT);
                if (!(name.endsWith(".png") || name.endsWith(".gif") || name.endsWith(".jpg")
                        || name.endsWith(".jpeg") || name.endsWith(".bmp"))) {
                    return Optional.empty();
                }
                byte[] data = filter.filter(entry);
                return isImage(data) ? Optional.of(data) : Optional.empty();
            } catch (RuntimeException ex) {
                // A filter that cannot read the file leaves the other views.
                return Optional.empty();
            }
        });
    }

    static boolean isImage(byte[] data) {
        if (data == null || data.length < 8) return false;
        boolean png = (data[0] & 0xff) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G';
        boolean gif = data[0] == 'G' && data[1] == 'I' && data[2] == 'F';
        boolean jpeg = (data[0] & 0xff) == 0xff && (data[1] & 0xff) == 0xd8;
        boolean bmp = data[0] == 'B' && data[1] == 'M';
        return png || gif || jpeg || bmp;
    }

    public PictureView(FileContentWindow parent, byte[] picture) {
        this.parent = parent;
        this.image = new Image(new ByteArrayInputStream(picture));
        this.imageView = new ImageView(image);
        this.imageView.setSmooth(false);     // keep pixels square and sharp when zoomed
        this.imageView.setPreserveRatio(true);
        StackPane pane = new StackPane(imageView);
        pane.setAlignment(Pos.CENTER);
        this.scrollPane = new ScrollPane(pane);
        this.scrollPane.setFitToWidth(true);
        this.scrollPane.setFitToHeight(true);
        Button smaller = FxUtils.createSmallButton("minus.png", _ -> setZoom(zoom - 1));
        Button larger = FxUtils.createSmallButton("plus.png", _ -> setZoom(zoom + 1));
        this.toolBar = new HBox(6, new Label("Zoom:"), smaller, larger);
        this.toolBar.setAlignment(Pos.CENTER_LEFT);
        // Small pictures (icons, Print Shop parts) start larger; full screens start at 1x or 2x.
        double width = Math.max(1, image.getWidth());
        setZoom((int) Math.max(1, Math.min(4, Math.floor(640 / width))));
    }

    private void setZoom(int value) {
        zoom = Math.max(1, Math.min(MAX_ZOOM, value));
        imageView.setFitWidth(image.getWidth() * zoom);
        imageView.setFitHeight(image.getHeight() * zoom);
        parent.updateStatusBar();
    }

    @Override
    public Node getViewNode() {
        return scrollPane;
    }

    @Override
    public ButtonConfig getButtonConfig() {
        return new ButtonConfig("Picture", "image-file-view.png");
    }

    @Override
    public Optional<Node> getAdditionalToolbarButtons() {
        return Optional.of(toolBar);
    }

    @Override
    public void copy() {
        ClipboardContent content = new ClipboardContent();
        content.putImage(image);
        Clipboard.getSystemClipboard().setContent(content);
    }

    @Override
    public String getStatusText() {
        return String.format("%d x %d pixels, shown at %dx", (int) image.getWidth(), (int) image.getHeight(), zoom);
    }
}
