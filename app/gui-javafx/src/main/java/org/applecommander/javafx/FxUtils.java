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
package org.applecommander.javafx;

import javafx.beans.property.BooleanProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.applecommander.javafx.settings.Settings;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public class FxUtils {
    public static Button createButton(String url, String text, EventHandler<ActionEvent> eventHandler) {
        ImageView imageView = new ImageView(imageUrl(url));
        imageView.setFitHeight(24);
        imageView.setFitWidth(24);
        imageView.setPreserveRatio(true);
        Label label = new Label(text);
        VBox vbox = new VBox(imageView, label);
        vbox.setSpacing(2);
        vbox.setAlignment(Pos.CENTER);
        Button button = new Button();
        button.setGraphic(vbox);
        button.setOnAction(eventHandler);
        button.setFocusTraversable(false);
        return button;
    }

    public static MenuButton createMenuButton(String url, String text) {
        ImageView imageView = new ImageView(imageUrl(url));
        imageView.setFitHeight(24);
        imageView.setFitWidth(24);
        imageView.setPreserveRatio(true);
        Label label = new Label(text);
        VBox vbox = new VBox(imageView, label);
        vbox.setSpacing(2);
        vbox.setAlignment(Pos.CENTER);
        MenuButton button = new MenuButton();
        button.setGraphic(vbox);
        button.setFocusTraversable(false);
        return button;
    }

    public static Button createSmallButton(String url, EventHandler<ActionEvent> eventHandler) {
        ImageView imageView = new ImageView(imageUrl(url));
        imageView.setFitHeight(16);
        imageView.setFitWidth(16);
        imageView.setPreserveRatio(true);
        Button button = new Button();
        button.setGraphic(imageView);
        button.setOnAction(eventHandler);
        button.setFocusTraversable(false);
        return button;
    }

    public static ToggleButton createToggleButton(String url, String text, ToggleGroup toggleGroup,
                                           EventHandler<ActionEvent> eventHandler) {
        ImageView imageView = new ImageView(imageUrl(url));
        imageView.setFitHeight(24);
        imageView.setFitWidth(24);
        Label label = new Label(text);
        VBox vbox = new VBox(imageView, label);
        vbox.setSpacing(2);
        vbox.setAlignment(Pos.CENTER);
        ToggleButton button = new ToggleButton();
        button.setGraphic(vbox);
        button.setOnAction(eventHandler);
        button.setToggleGroup(toggleGroup);
        button.setFocusTraversable(false);
        return button;
    }

    public static ToggleButton createOnOffButton(String urlOff, String urlOn, String text, EventHandler<ActionEvent> eventHandler) {
        ImageView imageView = new ImageView(imageUrl(urlOff));
        imageView.setFitHeight(24);
        imageView.setFitWidth(24);
        Label label = new Label(text);
        VBox vbox = new VBox(imageView, label);
        vbox.setSpacing(2);
        vbox.setAlignment(Pos.CENTER);
        ToggleButton button = new ToggleButton();
        button.setGraphic(vbox);
        button.setOnAction(eventHandler);
        button.setFocusTraversable(false);
        button.selectedProperty().addListener((_, _, _) -> {
            String imageUrl = button.isSelected()  ? urlOn : urlOff;
            imageView.setImage(new Image(imageUrl(imageUrl)));
        });
        return button;
    }

    public static Button createSmallToggleButton(String urlOff, String urlOn, BooleanProperty toggleState) {
        toggleState.setValue(false);
        ImageView imageView = new ImageView(imageUrl(urlOff));
        imageView.setFitHeight(16);
        imageView.setFitWidth(16);
        imageView.setPreserveRatio(true);
        Button button = new Button();
        button.setFocusTraversable(false);
        button.setGraphic(imageView);
        button.setOnAction(event -> {
            toggleState.setValue(!toggleState.getValue());
        });
        toggleState.addListener((_, _, _) -> {
            String imageUrl = toggleState.get() ? urlOn : urlOff;
            imageView.setImage(new Image(imageUrl(imageUrl)));
        });
        return button;
    }

    public static String imageUrl(String imageName) {
        return Objects.requireNonNull(FxUtils.class.getResource("/images/" + imageName)).toExternalForm();
    }

    public static void applyShortcutToButton(Scene scene, ButtonBase button, String tooltipText, KeyCombination keyCombination, Runnable runnable) {
        scene.getAccelerators().put(keyCombination, runnable);
        button.setOnAction(e -> runnable.run());
        button.setTooltip(new Tooltip(String.format("%s (%s)", tooltipText, keyCombination.getDisplayText().toUpperCase(Locale.ROOT))));
    }

    public static void showErrorDialog(String title, Throwable t) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(t.getMessage() == null ? "An unexpected error occurred." : t.getMessage());
        // Generate the stack trace
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        t.printStackTrace(pw);
        TextArea textArea = new TextArea(sw.toString());
        textArea.setEditable(false);
        alert.getDialogPane().setExpandableContent(textArea);
        alert.showAndWait();
    }

    public static void showErrorDialog(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(message);
        alert.showAndWait();
    }

    public static boolean showYesNoDialog(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        alert.setTitle(title);
        alert.setHeaderText(title);

        // See https://stackoverflow.com/questions/38799220/javafx-how-to-bring-dialog-alert-to-the-front-of-the-screen#43007782
        Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
        stage.setAlwaysOnTop(true);
        stage.toFront();

        return alert.showAndWait().map(ButtonType.YES::equals).orElse(false);
    }

    // Source - https://stackoverflow.com/a/23518314
    public static void centerNodeInScrollPane(ScrollPane scrollPane, Node node) {
        double h = scrollPane.getContent().getBoundsInLocal().getHeight();
        double y = (node.getBoundsInParent().getMaxY() +
                node.getBoundsInParent().getMinY()) / 2.0;
        double v = scrollPane.getViewportBounds().getHeight();
        scrollPane.setVvalue(scrollPane.getVmax() * ((y - 0.5 * v) / (h - v)));
    }

    public static Optional<File> getExportFileName(Stage stage, String title, String description, String extensions) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(title);
        FileChooser.ExtensionFilter filter = new FileChooser.ExtensionFilter(description, extensions);
        fileChooser.getExtensionFilters().add(filter);
        fileChooser.setSelectedExtensionFilter(filter);
        Settings.getLastExportDirectory().ifPresent(fileChooser::setInitialDirectory);
        File selectedFile = fileChooser.showSaveDialog(stage);
        if (selectedFile == null) {
            return Optional.empty();
        }
        Settings.setLastExportDirectory(selectedFile.getParentFile());
        return Optional.of(selectedFile);
    }
}
