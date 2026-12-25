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
package org.applecommander.javafx.filestore.view;

import com.webcodepro.applecommander.storage.FormattedDisk;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.Border;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.applecommander.filestore.FileStore;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.filestore.FileStoreWindow;
import org.applecommander.javafx.filestore.ViewMode;

import java.util.Optional;
import java.util.function.BiConsumer;

public class InformationView extends ScrollPane {
    private final FileStoreWindow fileStoreWindow;
    private final TilePane tilePane;
    private final Button renameVolumeButton = new Button("Rename Volume...");
    private final Button startupButton = new Button("Startup Program...");

    public InformationView(FileStoreWindow fileStoreWindow) {
        this.fileStoreWindow = fileStoreWindow;
        fileStoreWindow.fileStoreSelection().selectedItemProperty().addListener((_, _, newValue) -> {
            updateInformationPanes(newValue);
        });
        fileStoreWindow.changeCountProperty().addListener((_, _, changeCount) -> {
            if (changeCount != null && changeCount.intValue() > 0) {
                updateInformationPanes(fileStoreWindow.fileStoreSelection().getSelectedItem());
            }
        });

        tilePane = new TilePane();
        tilePane.setHgap(10);
        tilePane.setVgap(10);
        tilePane.setPadding(new Insets(10, 10, 10, 10));
        renameVolumeButton.setOnAction(_ -> selectedDisk().ifPresent(disk ->
                ask(disk, "Rename Volume", VolumeEdits.renamePrompt(disk), VolumeEdits.currentName(disk),
                        VolumeEdits::renameVolume)));
        startupButton.setOnAction(_ -> selectedDisk().ifPresent(disk ->
                ask(disk, "Startup Program", "Program DOS runs when this disk boots:",
                        VolumeEdits.startupProgram(disk).orElse(""),
                        (d, name) -> ((com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk) d).setStartupProgram(name))));
        HBox buttons = new HBox(10, renameVolumeButton, startupButton);
        buttons.setPadding(new Insets(10, 10, 0, 10));
        setContent(new VBox(buttons, tilePane));

        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        setVbarPolicy(ScrollBarPolicy.AS_NEEDED);

        visibleProperty().bind(fileStoreWindow.viewModeProperty().isEqualTo(ViewMode.INFORMATION));
        managedProperty().bind(visibleProperty());
    }

    private Optional<FormattedDisk> selectedDisk() {
        FileStore fileStore = fileStoreWindow.fileStoreSelection().getSelectedItem();
        return fileStore == null ? Optional.empty() : fileStore.get(FormattedDisk.class);
    }

    private void ask(FormattedDisk disk, String title, String prompt, String initial, BiConsumer<FormattedDisk,String> change) {
        TextInputDialog dialog = new TextInputDialog(initial);
        dialog.initOwner(fileStoreWindow.getPrimaryStage());
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(prompt);
        dialog.showAndWait().ifPresent(text -> {
            try {
                change.accept(disk, text);
                fileStoreWindow.addChange();
            } catch (RuntimeException e) {
                FxUtils.showErrorDialog("Unable to change the volume", e);
            }
        });
    }

    public void updateInformationPanes(FileStore fileStore) {
        Optional<FormattedDisk> disk = fileStore == null ? Optional.empty() : fileStore.get(FormattedDisk.class);
        renameVolumeButton.setVisible(disk.filter(VolumeEdits::canRenameVolume).isPresent());
        renameVolumeButton.setManaged(renameVolumeButton.isVisible());
        startupButton.setVisible(disk.flatMap(VolumeEdits::startupProgram).isPresent());
        startupButton.setManaged(startupButton.isVisible());
        tilePane.getChildren().clear();
        if (fileStore != null) {
            fileStore.information().forEach(group -> {
                GridPane gridPane = new GridPane(5,5);
                gridPane.setPadding(new Insets(10,10,10,10));
                Label title = new Label("--- " + group.title() + " ---");
                gridPane.add(title, 0, 0, 2, 1);
                GridPane.setHalignment(title, HPos.CENTER);
                for (int i=0; i<group.items().size(); i++) {
                    var item = group.items().get(i);
                    Label label = new Label(item.label());
                    Label value = new Label(item.value());
                    value.setWrapText(true);
                    gridPane.addRow(i+1, label, value);
                }
                gridPane.setBorder(Border.stroke(Color.BLACK));
                tilePane.getChildren().add(gridPane);
            });
        }
    }
}
