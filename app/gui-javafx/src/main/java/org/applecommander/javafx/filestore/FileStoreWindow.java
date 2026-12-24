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
package org.applecommander.javafx.filestore;

import com.webcodepro.applecommander.ui.AppleCommander;
import javafx.beans.binding.Bindings;
import javafx.beans.property.*;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCharacterCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.stage.FileChooser.ExtensionFilter;
import javafx.stage.Stage;
import org.applecommander.applesingle.AppleSingle;
import org.applecommander.bastools.api.BasTools;
import org.applecommander.capability.Capability;
import org.applecommander.javafx.BackgroundWork;
import org.applecommander.disassembler.api.Disassembler;
import org.applecommander.filestore.FileStore;
import org.applecommander.filestore.FileStoreFactory;
import org.applecommander.filestore.FileStores;
import org.applecommander.javafx.AppleCommanderFX;
import org.applecommander.javafx.FXControls;
import org.applecommander.javafx.content.FileContentWindow;
import org.applecommander.javafx.filestore.view.DiskUsageView;
import org.applecommander.javafx.filestore.view.FileView;
import org.applecommander.javafx.filestore.view.InformationView;
import org.applecommander.javafx.settings.RecentFiles;
import org.applecommander.javafx.settings.Settings;
import org.applecommander.javafx.settings.SettingsDialog;
import org.applecommander.javafx.wizard.CreateFileStoreWizard;
import org.applecommander.shrinkit.NuFileArchive;
import org.applecommander.source.Source;
import org.applecommander.source.Sources;
import org.applecommander.usage.DiskUsage;
import org.applecommander.util.BackupStrategy;
import org.applecommander.util.FileExtensions;
import org.applecommander.util.FileExtensions.FileExtension;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import static org.applecommander.javafx.FxUtils.*;

public class FileStoreWindow {
    private final BorderPane window;

    // Primary toolbar
    private final Button openFileButton;
    private final MenuButton recentFilesButton;
    private final Button createFileButton;
    private final Button saveFileButton;
    private final Button saveFileAsButton;
    private final Button settingsButton;
    private final Button aboutButton;
    private final ToggleButton filesViewButton;
    private final ToggleButton diskUsageViewButton;
    private final ToggleButton informationViewButton;

    // Content components
    private final StackPane contentPane;
    private final VBox landingPage;
    private final Button switchDiskButton;
    private final Label statusLabel;
    private final ProgressBar progressBar;
    private final Label progressLabel;
    private final Button cancelButton;
    private final FileView fileView;
    private final DiskUsageView diskUsageView;
    private final InformationView informationView;

    private final Stage primaryStage;
    private final FileStoreSelectionModel fileStoreSelection = new FileStoreSelectionModel();
    private final ObjectProperty<ViewMode> viewMode = new SimpleObjectProperty<>();
    private final BooleanProperty supportsDiskUsage = new SimpleBooleanProperty();
    private final IntegerProperty changeCount = new SimpleIntegerProperty();
    private final BooleanProperty canSave = new SimpleBooleanProperty();
    private final BooleanProperty busy = new SimpleBooleanProperty();
    private Runnable cancelAction;
    private final List<FileContentWindow> childWindows = new ArrayList<>();

    private String priorExtensionSelection;

    public FileStoreSelectionModel fileStoreSelection() {
        return fileStoreSelection;
    }
    public ObjectProperty<ViewMode> viewModeProperty() {
        return viewMode;
    }
    public IntegerProperty changeCountProperty() {
        return changeCount;
    }
    public void addChange() {
        changeCount.setValue(changeCount.getValue() + 1);
    }
    /// True while background work (open, save or import) runs for this window.
    public BooleanProperty busyProperty() {
        return busy;
    }

    public static void openNewWindow(List<FileStore> fileStores) {
        Objects.requireNonNull(fileStores);
        Stage stage = new Stage();
        try {
            FileStoreWindow controller = createWindow(stage);
            controller.openFileStore(fileStores, false);
            stage.toFront();
            stage.requestFocus();
        } catch (Exception ex) {
            throw new RuntimeException("Could not open new disk window", ex);
        }
    }

    public static FileStoreWindow createWindow(Stage stage) throws Exception {
        FileStoreWindow controller = new FileStoreWindow(stage);
        Scene scene = new Scene(controller.window, 1200, 700);
        stage.setTitle(AppleCommanderFX.buildTitle());
        stage.setScene(scene);
        stage.getIcons().addAll(
                new Image(imageUrl("AppleCommanderIcon-16x16.png")),
                new Image(imageUrl("AppleCommanderIcon-32x32.png")),
                new Image(imageUrl("AppleCommanderIcon-48x48.png")),
                new Image(imageUrl("AppleCommanderIcon-64x64.png"))
        );

        // Bind keyboard shortcuts in controller
        try {
            controller.bindScene(scene);
            controller.fileView.bindScene(scene);
            controller.diskUsageView.bindScene(scene);
        } catch (Exception ignored) {
        }

        stage.show();
        return controller;
    }

    public FileStoreWindow(Stage stage) {
        this.primaryStage = stage;
        stage.setOnCloseRequest(event -> {
            if (busy.get()) {
                // Closing now could exit the application while an image is half written.
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.initOwner(primaryStage);
                alert.setTitle("Still Working");
                alert.setHeaderText("AppleCommander is still working on this image.");
                alert.setContentText("Wait for it to finish, or use Cancel where it is offered, then close the window.");
                alert.showAndWait();
                event.consume();
                return;
            }
            if (changeCount.getValue() > 0) {
                if (!showYesNoDialog("Unsaved Data",
                        "This image has changes and has not been saved. Exit anyway?")) {
                    event.consume();
                    return;
                }
            }
            closeAllChildWindows();
        });

        openFileButton = createButton("open-file.png", "Open", _ -> openFile());
        recentFilesButton = new MenuButton("Recent");
        recentFilesButton.setTooltip(new Tooltip("Open a recently used disk image"));
        recentFilesButton.setFocusTraversable(false);
        // Rebuilt each time it opens, so images opened in other windows are listed too.
        recentFilesButton.setOnShowing(_ -> refreshRecentFilesMenu());
        refreshRecentFilesMenu();
        createFileButton = createButton("new-file.png", "Create", _ -> createFile());
        saveFileButton = createButton("save-file.png", "Save", _ -> saveFile());
        saveFileAsButton = createButton("save-as-file.png", "Save As...", _ -> saveFileAs());
        settingsButton = createButton("settings.png", "Settings", _ -> settings());
        aboutButton = createButton("about.png", "About", _ -> about());

        ToggleGroup viewModeGroup = new ToggleGroup();
        filesViewButton = createToggleButton("image-file-view.png", "Files", viewModeGroup, _ -> selectFilesContent());
        diskUsageViewButton = createToggleButton("image-usage-view.png", "Usage", viewModeGroup, _ -> selectDiskUsageContent());
        informationViewButton = createToggleButton("image-information-view.png", "Information", viewModeGroup, _ -> selectInformationView());
        HBox viewModeBox = new HBox(filesViewButton, diskUsageViewButton, informationViewButton);

        ToolBar toolBar = new ToolBar(
            openFileButton, recentFilesButton, createFileButton, saveFileButton, saveFileAsButton, settingsButton, aboutButton,
            new Separator(Orientation.VERTICAL),
            viewModeBox,
            new Separator(Orientation.VERTICAL)
        );

        saveFileButton.disableProperty().bind(changeCount.isEqualTo(0).or(canSave.not()));

        ImageView logo = new ImageView(imageUrl("AppleCommanderLogoLarge.png"));
        Label label = new Label("No disk image open. Use Open to browse for a disk image, or drop disk images here.");
        label.setTextFill(Color.BLACK);
        Rectangle border = new Rectangle();
        border.setWidth(logo.getImage().getWidth() + 50);
        border.setHeight(logo.getImage().getHeight() + 50);
        border.setArcHeight(20);
        border.setArcWidth(20);
        border.setFill(Color.BEIGE);
        border.setStroke(Color.BLACK);
        VBox logoBox = new VBox(logo, label);
        logoBox.setAlignment(Pos.CENTER);
        StackPane stackPane = new StackPane(border, logoBox);
        landingPage = new VBox(stackPane);
        landingPage.setAlignment(Pos.CENTER);

        fileView = new FileView(this, toolBar);
        diskUsageView = new DiskUsageView(this, toolBar);
        informationView = new InformationView(this);
        contentPane = new StackPane(landingPage, fileView, diskUsageView, informationView);

        ImageView imageView = new ImageView(imageUrl("switch-disks.png"));
        imageView.setFitHeight(16);
        imageView.setFitWidth(16);
        imageView.setPreserveRatio(true);
        switchDiskButton = new Button();
        switchDiskButton.setGraphic(imageView);
        switchDiskButton.setFocusTraversable(false);
        statusLabel = new Label("No disk image opened.");
        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);
        progressLabel = new Label();
        progressBar = new ProgressBar();
        progressBar.setPrefWidth(160);
        cancelButton = new Button("Cancel");
        cancelButton.setFocusTraversable(false);
        cancelButton.setCursor(Cursor.DEFAULT);
        cancelButton.setOnAction(_ -> {
            if (cancelAction != null) {
                cancelAction.run();
                cancelButton.setDisable(true);
            }
        });
        HBox footer = new HBox(switchDiskButton, statusLabel, footerSpacer, progressLabel, progressBar, cancelButton);
        footer.setSpacing(6);
        footer.setPadding(new Insets(6));
        footer.setAlignment(Pos.CENTER_LEFT);

        window = new BorderPane();
        window.setTop(toolBar);
        window.setCenter(contentPane);
        window.setBottom(footer);

        // Host files dropped on the window open as disk images. The file list of an open
        // image handles its own drops (it imports them) and consumes them, so only drops
        // on the rest of the window (the landing page, toolbar, footer and other views)
        // reach these handlers. Files dragged out of a file list are not accepted here.
        window.setOnDragOver(event -> {
            Dragboard db = event.getDragboard();
            if (!busy.get() && db.hasFiles() && !db.hasContent(FileView.APPLESINGLE_MIME)
                    && DiskImageDrop.hasCandidates(db.getFiles())) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });
        window.setOnDragDropped(event -> {
            Dragboard db = event.getDragboard();
            boolean accepted = !busy.get() && db.hasFiles() && !db.hasContent(FileView.APPLESINGLE_MIME);
            if (accepted) {
                // The drop is complete once the background open has started.
                openDiskImages(new ArrayList<>(db.getFiles()));
            }
            event.setDropCompleted(accepted);
            event.consume();
        });

        // While background work runs, the toolbar and content are disabled and only
        // the progress area (and Cancel, when the work offers it) is active.
        toolBar.disableProperty().bind(busy);
        contentPane.disableProperty().bind(busy);
        window.cursorProperty().bind(Bindings.when(busy).then(Cursor.WAIT).otherwise((Cursor) null));
        progressLabel.visibleProperty().bind(busy);
        progressLabel.managedProperty().bind(busy);
        progressBar.visibleProperty().bind(busy);
        progressBar.managedProperty().bind(busy);
        cancelButton.managedProperty().bind(cancelButton.visibleProperty());
        cancelButton.setVisible(false);

        filesViewButton.disableProperty().bind(fileStoreSelection.selectedItemProperty().isNull());
        diskUsageViewButton.disableProperty().bind(fileStoreSelection.selectedItemProperty().isNull().or(supportsDiskUsage.not()));
        informationViewButton.disableProperty().bind(fileStoreSelection.selectedItemProperty().isNull());

        // Cannot bind button selection, so we have a listener!
        viewMode.addListener((_, _, newValue) -> {
            filesViewButton.setSelected(newValue == ViewMode.FILES);
            diskUsageViewButton.setSelected(newValue == ViewMode.USAGE);
            informationViewButton.setSelected(newValue == ViewMode.INFORMATION);
        });

        landingPage.visibleProperty().bind(viewMode.isEqualTo(ViewMode.LANDING));
        landingPage.managedProperty().bind(landingPage.visibleProperty());

        switchDiskButton.disableProperty().bind(fileStoreSelection.sizeProperty().lessThan(2));
        switchDiskButton.visibleProperty().bind(switchDiskButton.disabledProperty().not());
        switchDiskButton.managedProperty().bind(switchDiskButton.disabledProperty().not());

        fileStoreSelection.selectedItemProperty().addListener((_, _, newValue) -> {
            if (newValue != null) {
                viewMode.setValue(ViewMode.FILES);
                supportsDiskUsage.setValue(newValue.get(DiskUsage.class).isPresent());

                // Making the save button state to be properties. The only one we should modify elsewhere is hasChanged.
                Source source = newValue.get(Source.class).orElseThrow();
                changeCount.setValue(source.hasChanged() ? 1 : 0);
                canSave.setValue(source.can(Capability.SAVE_SOURCE));

                displayDisk();
            }
        });

        viewMode.set(ViewMode.LANDING);
    }

    public void addChildWindow(FileContentWindow contentWindow) {
        Objects.requireNonNull(contentWindow);
        childWindows.add(contentWindow);
    }
    public void removeChildWindow(FileContentWindow contentWindow) {
        Objects.requireNonNull(contentWindow);
        childWindows.remove(contentWindow);
    }
    public void closeAllChildWindows() {
        childWindows.forEach(FileContentWindow::close);
        childWindows.clear();
    }

    public Stage getPrimaryStage() {
        return primaryStage;
    }

    public void bindScene(Scene scene) {
        // Keyboard shortcuts would bypass the disabled toolbar, so drop them while busy.
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (busy.get()) {
                event.consume();
            }
        });

        // Open: Shortcut + o (lowercase)
        applyShortcutToButton(scene, openFileButton, "Open Disk",
                new KeyCharacterCombination("o", KeyCombination.SHORTCUT_DOWN), this::openFile);

        // Shortcut+1 etc for information panes
        applyShortcutToButton(scene, filesViewButton, "View File Listing",
                new KeyCharacterCombination("1", KeyCombination.SHORTCUT_DOWN), this::selectFilesContent);
        applyShortcutToButton(scene, diskUsageViewButton, "Disk Usage",
                new KeyCharacterCombination("2", KeyCombination.SHORTCUT_DOWN), this::selectDiskUsageContent);
        applyShortcutToButton(scene, informationViewButton, "Information",
                new KeyCharacterCombination("3", KeyCombination.SHORTCUT_DOWN), this::selectInformationView);

        // Shortcut+Esc to switch disks
        applyShortcutToButton(scene, switchDiskButton, "Switch Disks",
                new KeyCharacterCombination("x", KeyCombination.SHORTCUT_DOWN), this::switchDisk);
    }

    private void openFile() {
        if (busy.get()) {
            return;
        }
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Open Apple II disk image");
        Settings.getLastOpenedDirectory().ifPresent(fileChooser::setInitialDirectory);
        for (FileExtension extension : FileExtensions.FILE_FILTERS) {
            ExtensionFilter filter = new ExtensionFilter(extension.description(), extension.extensions());
            fileChooser.getExtensionFilters().add(filter);
            if (Objects.equals(extension.description(), this.priorExtensionSelection)) {
                fileChooser.setSelectedExtensionFilter(filter);
            }
        }

        File selectedFile = fileChooser.showOpenDialog(primaryStage);
        if (selectedFile == null) {
            return;
        }
        this.priorExtensionSelection = fileChooser.getSelectedExtensionFilter().getDescription();
        Settings.setLastOpenedDirectory(selectedFile.getParentFile());
        openImageFile(selectedFile);
    }

    /// Read one disk image in the background and show it as Open does: in this window,
    /// asking about a new window when an image is already open. A recognized image is
    /// remembered in the recent list.
    private void openImageFile(File selectedFile) {
        if (busy.get()) {
            return;
        }
        Task<FileStoreFactory.Context> task = new Task<>() {
            @Override
            protected FileStoreFactory.Context call() throws Exception {
                updateMessage("Opening " + selectedFile.getName() + "...");
                return readFile(selectedFile);
            }
        };
        runInBackground(task, null, inspected -> {
            if (!inspected.fileStores.isEmpty()) {
                Settings.addRecentFile(selectedFile);
                refreshRecentFilesMenu();
            }
            showInspected(inspected);
        }, t -> showErrorDialog("Could not open file", t));
    }

    /// Open host files as disk images (dropped files and files named on the command line).
    /// They are read in the background. The first recognized image opens in this window
    /// when it is empty; every other one opens in a new window, so an open image is never
    /// replaced. Files that do not open are reported together in one message.
    public void openDiskImages(List<File> files) {
        if (busy.get() || files.isEmpty()) {
            return;
        }
        Task<DiskImageDrop.Result> task = new Task<>() {
            @Override
            protected DiskImageDrop.Result call() {
                updateMessage(files.size() == 1
                        ? "Opening " + files.getFirst().getName() + "..."
                        : String.format("Opening %d files...", files.size()));
                return DiskImageDrop.inspect(files);
            }
        };
        runInBackground(task, null, this::showDropped,
                t -> showErrorDialog("Could not open files", t));
    }

    private void showDropped(DiskImageDrop.Result result) {
        for (DiskImageDrop.Opened opened : result.opened()) {
            try {
                if (fileStoreSelection.isEmpty()) {
                    openFileStore(opened.fileStores(), false);
                } else {
                    openNewWindow(opened.fileStores());
                }
                Settings.addRecentFile(opened.file());
            } catch (Throwable t) {
                showErrorDialog("Could not open " + opened.file().getName(), t);
            }
        }
        refreshRecentFilesMenu();
        if (!result.hasProblems()) {
            return;
        }
        if (result.opened().isEmpty() && result.unrecognized().isEmpty() && result.unreadable().size() == 1) {
            DiskImageDrop.Unreadable unreadable = result.unreadable().getFirst();
            showErrorDialog("Could not open " + unreadable.file().getName(), unreadable.error());
            return;
        }
        StringBuilder content = new StringBuilder();
        if (!result.unrecognized().isEmpty()) {
            content.append("Not recognized as disk images:\n");
            result.unrecognized().forEach(file -> content.append("* ").append(file.getName()).append("\n"));
        }
        if (!result.unreadable().isEmpty()) {
            content.append("Could not be read:\n");
            result.unreadable().forEach(unreadable -> {
                content.append("* ").append(unreadable.file().getName());
                if (unreadable.error().getMessage() != null) {
                    content.append(" (").append(unreadable.error().getMessage()).append(")");
                }
                content.append("\n");
            });
        }
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.initOwner(primaryStage);
        alert.setTitle("Unable to open image");
        alert.setHeaderText(result.opened().isEmpty()
                ? "No disk image was opened."
                : String.format("%d of %d files opened.", result.opened().size(),
                        result.opened().size() + result.unrecognized().size() + result.unreadable().size()));
        alert.setContentText(content.toString());
        alert.showAndWait();
    }

    /// Rebuild the Recent menu from the settings. Images that no longer exist are left
    /// out and forgotten.
    private void refreshRecentFilesMenu() {
        RecentFiles stored = Settings.getRecentFiles();
        RecentFiles recent = stored.existing();
        if (!recent.paths().equals(stored.paths())) {
            Settings.setRecentFiles(recent);
        }
        List<MenuItem> items = new ArrayList<>();
        for (String path : recent.paths()) {
            File file = new File(path);
            MenuItem item = new MenuItem(file.getName());
            item.setMnemonicParsing(false);
            item.setOnAction(_ -> openImageFile(file));
            items.add(item);
        }
        if (items.isEmpty()) {
            MenuItem none = new MenuItem("No recent disk images");
            none.setDisable(true);
            items.add(none);
        } else {
            MenuItem clear = new MenuItem("Clear Recent List");
            clear.setOnAction(_ -> {
                Settings.setRecentFiles(RecentFiles.empty());
                refreshRecentFilesMenu();
            });
            items.add(new SeparatorMenuItem());
            items.add(clear);
        }
        recentFilesButton.getItems().setAll(items);
    }

    private void showInspected(FileStoreFactory.Context inspected) {
        if (!inspected.fileStores.isEmpty()) {
            openFileStore(inspected.fileStores, true);
        }
        else if (!inspected.messages.isEmpty()) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("Unable to open image");
            alert.setHeaderText("Image format not recognized.");
            StringBuilder content = new StringBuilder();
            content.append("Errors occurred while opening image:\n");
            inspected.messages.forEach(message -> {
                content.append("* ").append(message.message()).append("\n");
            });
            alert.setContentText(content.toString());
            Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
            stage.setAlwaysOnTop(true);
            alert.showAndWait();
        }
        else {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("Unable to open image");
            alert.setHeaderText("Image format not recognized.");
            alert.setContentText("The image format was not recognized. No error occurred.");
            Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
            stage.setAlwaysOnTop(true);
            alert.showAndWait();
        }
    }

    public void openFileStore(List<FileStore> fileStores, boolean promptForWindow) {
        Objects.requireNonNull(fileStores);
        if (promptForWindow && !fileStoreSelection.isEmpty()) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.initOwner(primaryStage);
            alert.setTitle("Open image");
            alert.setHeaderText("An image is already open.");
            alert.setContentText("Would you like to open this image in the current window or in a new window?");
            ButtonType newWindow = new ButtonType("New Window", ButtonBar.ButtonData.YES);
            ButtonType thisWindow = new ButtonType("This Window", ButtonBar.ButtonData.NO);
            ButtonType cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
            alert.getButtonTypes().setAll(thisWindow, newWindow, cancel);

            Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
            stage.setAlwaysOnTop(true);
            Optional<ButtonType> result = alert.showAndWait();
            if (result.isEmpty() || result.get() == cancel) {
                return;
            }
            if (result.get() == newWindow) {
                openNewWindow(fileStores);
                return;
            }
            if (changeCount.getValue() > 0) {
                if (!showYesNoDialog("Unsaved Data",
                        "This image has changes and has not been saved. Open anyway?")) {
                    return;
                }
            }
        }

        // Clean up anything being looked at
        closeAllChildWindows();

        try {
            fileStoreSelection.changeFileStores(fileStores);
            if (fileStoreSelection.isEmpty()) {
                closeDisk();
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("Unable to open image");
                alert.setHeaderText("Image format not recognized.");
                alert.setContentText("The image format was not recognized. No error occurred.");
                Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
                stage.setAlwaysOnTop(true);
                alert.showAndWait();
                return;
            }
            viewMode.setValue(ViewMode.FILES);
            primaryStage.setTitle(AppleCommanderFX.buildTitle(fileStores.getFirst().get(Source.class).orElseThrow().getName()));
        } catch (Throwable t) {
            showErrorDialog("Could not open disk image", t);
        }
    }

    public void createFile() {
        CreateFileStoreWizard wizard = new CreateFileStoreWizard();
        if (wizard.showAndWait(primaryStage)) {
            List<FileStore> fileStores = wizard.getFileStores();
            openFileStore(fileStores, true);
            changeCount.set(changeCount.get() + 1);
        }
    }

    public void saveFile() {
        if (busy.get() || fileStoreSelection.isEmpty()) {
            return;
        }
        FileStore fileStore = fileStoreSelection.getSelectedItem();
        BackupStrategy backupStrategy = Settings.getBackupStrategy();
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                updateMessage("Saving...");
                fileStore.flush();
                Source source = fileStore.get(Source.class).orElseThrow();
                if (!source.hasChanged()) {
                    return false;
                }
                // A source is not always backed by a file, so only backup if we have a Path
                Optional<Path> opt = fileStore.get(Path.class);
                if (opt.isPresent()) {
                    backupStrategy.backup(opt.get().toString());
                }
                source.save();
                return true;
            }
        };
        // Only mark the image saved once the save has succeeded.
        runInBackground(task, null, saved -> {
            if (saved) {
                changeCount.setValue(0);
            }
        }, t -> showErrorDialog("Could not save file", t));
    }

    /**
     * Read and inspect a disk image file. A file that cannot be read (missing,
     * locked, empty, or not a recognized source) is passed to onError, and
     * the result is empty; unrecognized formats still return a context with
     * messages.
     */
    static Optional<FileStoreFactory.Context> inspectFile(File file, Consumer<Throwable> onError) {
        try {
            return Optional.of(readFile(file));
        } catch (Throwable t) {
            onError.accept(t);
            return Optional.empty();
        }
    }

    /// Read and inspect a disk image file, throwing if it cannot be read. Safe to call
    /// from a background thread: it does not touch the interface.
    static FileStoreFactory.Context readFile(File file) throws IOException {
        Source source = Sources.create(file)
                .orElseThrow(() -> new IOException("Unable to read " + file));
        return FileStores.inspect(source);
    }

    /// Run a task on the shared background executor while this window shows it is busy.
    /// The handlers run on the JavaFX thread. When onCancel is not null, a Cancel button
    /// is shown and calls it; the task is expected to notice and finish early on its own.
    /// While busy, the toolbar, content and keyboard shortcuts are disabled and the
    /// window cannot be closed.
    public <T> void runInBackground(Task<T> task, Runnable onCancel, Consumer<T> onSuccess,
                                    Consumer<Throwable> onFailure) {
        if (busy.get()) {
            throw new IllegalStateException("Background work is already running for this window");
        }
        cancelAction = onCancel;
        cancelButton.setVisible(onCancel != null);
        cancelButton.setDisable(false);
        progressBar.progressProperty().bind(task.progressProperty());
        progressLabel.textProperty().bind(task.messageProperty());
        busy.set(true);
        task.setOnSucceeded(_ -> {
            endBackgroundWork();
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(_ -> {
            endBackgroundWork();
            onFailure.accept(task.getException());
        });
        task.setOnCancelled(_ -> endBackgroundWork());
        BackgroundWork.execute(task);
    }

    private void endBackgroundWork() {
        progressBar.progressProperty().unbind();
        progressLabel.textProperty().unbind();
        progressLabel.setText("");
        cancelAction = null;
        cancelButton.setVisible(false);
        busy.set(false);
    }

    public void saveFileAs() {
        if (busy.get() || fileStoreSelection.isEmpty()) {
            return;
        }
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Save Apple II disk image");
        Settings.getLastOpenedDirectory().ifPresent(fileChooser::setInitialDirectory);
        for (FileExtension extension : FileExtensions.FILE_FILTERS) {
            fileChooser.getExtensionFilters().add(new ExtensionFilter(extension.description(), extension.extensions()));
        }

        FileStore fileStore = fileStoreSelection.getSelectedItem();
        Source source = fileStore.get(Source.class).orElseThrow();
        fileChooser.setInitialFileName(source.getName());
        File selectedFile = fileChooser.showSaveDialog(primaryStage);
        if (selectedFile == null) {
            return;
        }
        Settings.setLastOpenedDirectory(selectedFile.getParentFile());

        Task<FileStoreFactory.Context> task = new Task<>() {
            @Override
            protected FileStoreFactory.Context call() throws Exception {
                updateMessage("Saving " + selectedFile.getName() + "...");
                fileStore.flush();
                Files.write(selectedFile.toPath(), source.readAllBytes().asBytes(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                return readFile(selectedFile);
            }
        };
        // The new image replaces the current one (and resets the change count) only after
        // the write and the re-read succeed; on failure the unsaved image stays open.
        runInBackground(task, null, inspected -> openFileStore(inspected.fileStores, false),
                t -> showErrorDialog("Could not save file", t));
    }

    public void settings() {
        SettingsDialog dialog = new SettingsDialog();
        dialog.showAndWait(primaryStage);
    }

    public void about() {
        Dialog<ButtonBar.ButtonData> dialog = new Dialog<>();
        dialog.setTitle("About AppleCommanderFX");

        URL imageURL = getClass().getResource("/images/AppleCommanderLogoSmall.png");
        Objects.requireNonNull(imageURL);
        ImageView imageView = new ImageView(imageURL.toExternalForm());
        VBox imagePane = new VBox(imageView);
        imagePane.setPadding(new Insets(0, 0, 10, 0));
        imagePane.setStyle("-fx-background-color: white;");
        imagePane.setAlignment(Pos.CENTER);

        dialog.getDialogPane().setHeader(imagePane);
        dialog.getDialogPane().setContent(FXControls.vertical()
                .alignment(Pos.CENTER)
                .spacing(5)
                .largeBold("AppleCommanderFX")
                .label("Version %s", AppleCommander.VERSION)
                .node(FXControls.horizontal()
                        .alignment(Pos.CENTER)
                        .spacing(5)
                        .label("Visit:")
                        .link("website", "https://applecommander.github.io/")
                        .link("github", "https://github.com/AppleCommander/AppleCommander")
                        .get())
                .table(2,
                        "AppleSingle:", AppleSingle.VERSION,
                        "BASIC Tools:", BasTools.VERSION,
                        "Disassembler:", Disassembler.class.getPackage().getImplementationVersion(),
                        "ShrinkIt:", NuFileArchive.VERSION)
                .get());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK);
        dialog.showAndWait();
    }

    private void switchDisk() {
        if (busy.get()) {
            return;
        }
        if (fileStoreSelection.getSelectedIndex()+1 < fileStoreSelection.getItemCount()) {
            fileStoreSelection.selectNext();
        }
        else {
            fileStoreSelection.selectFirst();
        }
        Optional<Source> source = fileStoreSelection.getSelectedItem().get(Source.class);
        primaryStage.setTitle(AppleCommanderFX.buildTitle(source.map(Source::getName).orElse("Unknown")));
    }

    private void closeDisk() {
        fileStoreSelection.clearFileStores();
        viewMode.setValue(ViewMode.LANDING);
        fileView.clear();
        statusLabel.setText("No disk image opened.");
        if (primaryStage != null) {
            primaryStage.setTitle(AppleCommanderFX.buildTitle());
        }
    }

    private void selectFilesContent() {
        viewMode.setValue(ViewMode.FILES);
    }

    private void selectInformationView() {
        viewMode.setValue(ViewMode.INFORMATION);
    }

    private void selectDiskUsageContent() {
        viewMode.setValue(ViewMode.USAGE);
    }

    private void displayDisk() {
        FileStore fileStore = fileStoreSelection.getSelectedItem();

        // Enable disk-usage only if the disk reports support
        boolean supported = fileStore.get(DiskUsage.class).isPresent();
        if (!supported && viewMode.isEqualTo(ViewMode.USAGE).get()) {
            // fall back to files view
            viewMode.setValue(ViewMode.FILES);
        }

        refreshDiskView();
    }

    private void refreshDiskView() {
        if (fileStoreSelection.isEmpty()) {
            return;
        }

        try {
            if (viewMode.isEqualTo(ViewMode.USAGE).get()) {
                // Render the disk usage map
                //renderDiskUsage(diskUsageCanvas.getCanvas());
                statusLabel.setText(buildDiskStatusText());
                return;
            }
            // Files view
            //populateDiskRows();
            statusLabel.setText(buildDiskStatusText());
        } catch (Throwable t) {
            showErrorDialog("Could not read files from disk image", t);
            fileView.clear();
            statusLabel.setText("No disk image opened.");
        }
    }

    private String buildDiskStatusText() {
        if (fileStoreSelection.isEmpty()) {
            return "No disk image opened.";
        }
        FileStore currentDisk = fileStoreSelection.getSelectedItem();
        if (fileStoreSelection.getItemCount() > 1) {
            return String.format("Current disk (%d of %d): %s", fileStoreSelection.getSelectedIndex()+1,
                    fileStoreSelection.getItemCount(), currentDisk.getLabel());
        }
        return "Current disk: " + currentDisk.getLabel();
    }

    private void showErrorDialog(String message, Throwable t) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Disk Browser Error");
        alert.setHeaderText(message);
        alert.setContentText(t.getMessage() == null ? "An unexpected error occurred." : t.getMessage());
        alert.showAndWait();
    }

}
