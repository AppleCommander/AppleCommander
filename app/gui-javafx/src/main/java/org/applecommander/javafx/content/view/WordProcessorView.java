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

import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.text.TextAlignment;
import javafx.stage.FileChooser;
import org.applecommander.converter.ConverterRepository;
import org.applecommander.converter.WordProcessorConverter;
import org.applecommander.converter.WordProcessorConverter.Control;
import org.applecommander.converter.WordProcessorConverter.DocumentSection;
import org.applecommander.converter.WordProcessorConverter.EventHandler;
import org.applecommander.filestore.FileEntry;
import org.applecommander.generator.WordProcessorHTMLGenerator;
import org.applecommander.generator.WordProcessorPDFGenerator;
import org.applecommander.javafx.FxUtils;
import org.applecommander.javafx.content.FileContentWindow;
import org.applecommander.javafx.settings.Settings;
import org.applecommander.resource.FontFamily;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Optional;

/// Provides a common view to word processing documents.
public class WordProcessorView extends FormattedTextView {
    private final String fileTypeText;
    private final WordProcessorConverter converter;
    private final ToolBar toolBar;
    private final ToggleButton showDetail;
    private final double smallestFontSize;
    private String applicationName;

    public WordProcessorView(FileContentWindow parent) {
        FileEntry fileEntry = parent.getFileEntry();
        this.fileTypeText = fileEntry.getProdosAttributes().fileTypeText();
        this.converter = ConverterRepository.getWordProcessor(fileEntry).orElseThrow();
        super(parent);
        this.showDetail = FxUtils.createOnOffButton("page-layout-details.png", "page-layout-details.png", "Details", e -> {
            double position = scrollPane.getEstimatedScrollY();
            refresh();
            scrollPane.scrollYToPixel(position);
        });
        MenuItem exportAsHTML = new MenuItem("HTML...");
        exportAsHTML.setOnAction(this::exportFileAsHTML);
        MenuItem exportAsPDF = new MenuItem("PDF...");
        exportAsPDF.setOnAction(this::exportFileAsPDF);
        MenuButton exportButton = FxUtils.createMenuButton("export-document.png", "Export");
        exportButton.getItems().addAll(exportAsHTML, exportAsPDF);
        this.toolBar = new ToolBar(showDetail, exportButton);

        // Figure out the baseline font size
        FontSizeCaptureEventHandler captureHandler = new FontSizeCaptureEventHandler();
        converter.convert(captureHandler);
        this.smallestFontSize = captureHandler.getFontSize();
        refresh();
    }

    private Optional<File> getExportFileName(String title, String description, String extensions) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(title);
        FileChooser.ExtensionFilter filter = new FileChooser.ExtensionFilter(description, extensions);
        fileChooser.getExtensionFilters().add(filter);
        fileChooser.setSelectedExtensionFilter(filter);
        Settings.getLastExportDirectory().ifPresent(fileChooser::setInitialDirectory);
        File selectedFile = fileChooser.showSaveDialog(parent.getStage());
        if (selectedFile == null) {
            return Optional.empty();
        }
        Settings.setLastExportDirectory(selectedFile.getParentFile());
        return Optional.of(selectedFile);
    }

    private void exportFileAsPDF(ActionEvent actionEvent) {
        getExportFileName("Export as PDF", "PDF Document", "*.pdf").ifPresent(file -> {
            try {
                double requestedFontSize = parent.fontSizeProperty().getValue();
                double fontAdjustment = requestedFontSize - smallestFontSize;
                WordProcessorPDFGenerator generator = new WordProcessorPDFGenerator(parent.getFileEntry().getName(),
                        (int)fontAdjustment);
                converter.convert(generator);
                Files.write(file.toPath(), generator.getPDF());
            } catch (IOException e) {
                FxUtils.showErrorDialog("Error exporting as PDF", e);
            }
        });
    }

    private void exportFileAsHTML(ActionEvent actionEvent) {
        getExportFileName("Export as HTML", "HTML Document", "*.html").ifPresent(file -> {
            try {
                double requestedFontSize = parent.fontSizeProperty().getValue();
                double fontAdjustment = requestedFontSize - smallestFontSize;
                WordProcessorHTMLGenerator generator = new WordProcessorHTMLGenerator((int)fontAdjustment);
                converter.convert(generator);
                Files.writeString(file.toPath(), generator.get());
            } catch (IOException e) {
                FxUtils.showErrorDialog("Error exporting as HTML", e);
            }
        });
    }

    /// Refresh the contents of the text area.
    @Override
    public void refresh() {
        textArea.replaceText("");
        double requestedFontSize = parent.fontSizeProperty().getValue();
        boolean showDetail = this.showDetail != null && this.showDetail.isSelected();
        final StyleTracker styleTracker = new StyleTracker(requestedFontSize,
                smallestFontSize == 0 ? 0 : requestedFontSize - smallestFontSize);
        textArea.setParagraphStyle(textArea.getCurrentParagraph(), styleTracker.getTextStyle());
        WordProcessorEventHandler wpEventHandler = new WordProcessorEventHandler(styleTracker, showDetail);
        try {
            converter.convert(wpEventHandler);
        } catch (Throwable t) {
            FxUtils.showErrorDialog("Error converting document", t);
        }
    }

    /// Get the toggle button configuration. The `FileContentWindow` will set up the toolbar
    /// with this button. When the button is clicked, the view will be displayed.
    @Override
    public ButtonConfig getButtonConfig() {
        return new ButtonConfig(fileTypeText, "document.png");
    }

    /// Provide any additional toolbar items. Note that a single button can be returned
    /// with as a `Button` but multiple buttons should be in an `HBox` or similar
    /// container.
    public Optional<Node> getAdditionalToolbarButtons() {
        return Optional.of(toolBar);
    }

    /// Perform a copy of the contents to the clipboard.
    @Override
    public void copy() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(textArea.getText());
        try {
            double requestedFontSize = parent.fontSizeProperty().getValue();
            double fontAdjustment = requestedFontSize - smallestFontSize;
            WordProcessorHTMLGenerator generator = new WordProcessorHTMLGenerator((int)fontAdjustment);
            converter.convert(generator);
            content.putHtml(generator.get());
        } catch (Throwable _) {
            // ignore
        }
        clipboard.setContent(content);
    }

    /// Additional text for the status bar.
    @Override
    public String getStatusText() {
        return applicationName;
    }

    /// The RichTextFX component takes styling by CSS, and the styles replace the existing
    /// style. This component tracks current state and builds the appropriate CSS style
    /// when requested. It also tracks if there have been changes to reduce the number
    /// of styles being applied.
    public static class StyleTracker {
        private double fontSize;
        private final double fontAdjustment;
        private String fontFace = "monospace";
        private boolean bold = false;
        private boolean underline = false;
        private boolean italic = false;
        private boolean superscript = false;
        private boolean subscript = false;
        private TextAlignment alignment = TextAlignment.LEFT;

        public StyleTracker(double baseFontSize, double fontAdjustment) {
            this.fontSize = baseFontSize;
            this.fontAdjustment = fontAdjustment;
        }

        public void setAlignment(TextAlignment alignment) {
            this.alignment = alignment;
        }
        public void setBold(boolean bold) {
            this.bold = bold;
        }
        public void setFontSize(double fontSize) {
            this.fontSize = fontSize + fontAdjustment;
        }
        public void setFontFace(String fontFace) {
            this.fontFace = fontFace;
        }
        public void setItalic(boolean italic) {
            this.italic = italic;
        }
        public void setUnderline(boolean underline) {
            this.underline = underline;
        }
        public void setSuperscript(boolean superscript) {
            this.superscript = superscript;
        }
        public void setSubscript(boolean subscript) {
            this.subscript = subscript;
        }

        public String getTextStyle() {
            StringBuilder sb = new StringBuilder();
            sb.append("-fx-font: ");
            if (italic) {
                sb.append("italic ");
            }
            if (bold) {
                sb.append("bold ");
            }
            sb.append(String.format("%f %s; ", fontSize, fontFace));
            if (superscript) {
                sb.append("-fx-translate-y: ");
                sb.append(fontSize * -0.3);
            }
            if (subscript) {
                sb.append("-fx-translate-y: ");
                sb.append(fontSize * 0.3);
            }
            if (underline) {
                sb.append("-fx-underline: true; ");
            }
            return sb.toString();
        }
        public String getParagraphStyle() {
            if (alignment != TextAlignment.LEFT) {
                return String.format("-fx-text-alignment: %s; ", alignment.name().toLowerCase());
            }
            return "";
        }
    }

    /// A simple event handler for the sole purpose of identifying the smallest font
    /// size in the document and then aligning it with what the user requests.
    private static class FontSizeCaptureEventHandler implements EventHandler {
        private double fontSize = Double.MAX_VALUE;

        public double getFontSize() {
            return fontSize;
        }

        /// Indicates the name (and version, if applicable) of the source application.
        @Override
        public void name(String name) {
            // Do Nothing
        }

        /// Add a text string into the resulting document.
        @Override
        public void text(String text) {
            // Do Nothing
        }

        /// Handler a control element. Note that some elements _can_ have parameters, but
        /// they can vary across formats, so supply sensible defaults and code for the no-args
        /// situations.
        @Override
        public void control(Control control, int... args) {
            if (control == Control.FONT_SIZE) {
                if (args.length > 0) {
                    fontSize = Math.min(fontSize, args[0]);
                }
            }
        }

        /// Identifies which section of the document is being processed.
        @Override
        public void section(DocumentSection documentSection) {
            // Do Nothing
        }

        /// Indicate what type of font to use. It is likely that the font does not exist
        /// on the system, so leaving that to implementation to "figure it out."
        @Override
        public void font(FontFamily fontFamily) {
            // Do Nothing
        }
    }

    /// Process the word processor events and create the document for the screen.
    private class WordProcessorEventHandler implements EventHandler {
        private final StyleTracker styleTracker;
        private final boolean showDetail;
        private DocumentSection currentSection;

        public WordProcessorEventHandler(StyleTracker styleTracker, boolean showDetail) {
            this.styleTracker = styleTracker;
            this.showDetail = showDetail;
            this.currentSection = DocumentSection.BODY;
        }

        /// Indicates the name (and version, if applicable) of the source application.
        @Override
        public void name(String name) {
            applicationName = name;
        }

        /// Add a text string into the resulting document.
        @Override
        public void text(String text) {
            if (!showDetail && currentSection != DocumentSection.BODY) return;
            if (showDetail) {
                // Stick the paragraph symbol at the line ending; make spaces visible.
                text = text.replace("\n", "¶\n")
                        .replace(" ", "·");
            }
            textArea.setParagraphStyle(textArea.getCurrentParagraph(), styleTracker.getParagraphStyle());
            int start = textArea.getLength();
            textArea.appendText(text);
            int end = textArea.getLength();
            textArea.setStyle(start, end, styleTracker.getTextStyle());
        }

        /// Handler a control element. Note that some elements _can_ have parameters, but
        /// they can vary across formats, so supply sensible defaults and code for the no-args
        /// situations.
        @Override
        public void control(WordProcessorConverter.Control control, int... args) {
            if (!showDetail && currentSection != DocumentSection.BODY) return;
            switch (control) {
                case BEGIN_BOLD -> styleTracker.setBold(true);
                case END_BOLD -> styleTracker.setBold(false);
                case BEGIN_UNDERLINE -> styleTracker.setUnderline(true);
                case END_UNDERLINE -> styleTracker.setUnderline(false);
                case BEGIN_ITALIC -> styleTracker.setItalic(true);
                case END_ITALIC -> styleTracker.setItalic(false);
                case BEGIN_SUPERSCRIPT -> styleTracker.setSuperscript(true);
                case END_SUPERSCRIPT -> styleTracker.setSuperscript(false);
                case BEGIN_SUBSCRIPT -> styleTracker.setSubscript(true);
                case END_SUBSCRIPT -> styleTracker.setSubscript(false);
                case FONT_SIZE -> {
                    if (args.length > 0) {
                        styleTracker.setFontSize(args[0]);
                    }
                }
                case ALIGN_LEFT -> {
                    styleTracker.setAlignment(TextAlignment.LEFT);
                    showControlDetail("Left");
                }
                case ALIGN_CENTER -> {
                    styleTracker.setAlignment(TextAlignment.CENTER);
                    showControlDetail("Center");
                }
                case ALIGN_RIGHT -> {
                    styleTracker.setAlignment(TextAlignment.RIGHT);
                    showControlDetail("Right");
                }
                case ALIGN_JUSTIFY -> {
                    styleTracker.setAlignment(TextAlignment.JUSTIFY);
                    showControlDetail("Justified");
                }
                case SHOW_PAGE_NUMBER -> textArea.appendText("[Page#]");
                case PAGE_BREAK -> showControlDetail("Page Break");
                case NONBREAKING_SPACE -> textArea.appendText("\u00A0");
                default -> {}
            }
        }

        private void showControlDetail(String text) {
            if (showDetail) {
                textArea.appendText("\n");
                textArea.setParagraphStyle(textArea.getCurrentParagraph(), styleTracker.getParagraphStyle());
                int start = textArea.getLength();
                textArea.appendText("---------- ");
                textArea.appendText(text);
                textArea.appendText(" ----------");
                int end = textArea.getLength();
                textArea.appendText("\n");
                textArea.setStyle(start, end, "-fx-fill: gray;");
            }
        }

        /// Identifies which section of the document is being processed.
        @Override
        public void section(WordProcessorConverter.DocumentSection documentSection) {
            if (showDetail) {
                showControlDetail(documentSection.name().toLowerCase());
            }
            this.currentSection = documentSection;
        }

        /// Indicate what type of font to use. It is likely that the font does not exist
        /// on the system, so leaving that to implementation to "figure it out."
        @Override
        public void font(FontFamily fontFamily) {
            styleTracker.setFontFace(fontFamily.fixedWidth ? "monospace" : "system");
        }
    }
}
