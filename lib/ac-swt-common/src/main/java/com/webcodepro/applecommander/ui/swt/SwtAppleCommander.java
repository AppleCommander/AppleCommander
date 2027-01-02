/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2002-2022 by Robert Greene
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
package com.webcodepro.applecommander.ui.swt;

import com.webcodepro.applecommander.storage.*;
import com.webcodepro.applecommander.ui.AppleCommander;
import com.webcodepro.applecommander.ui.UiBundle;
import com.webcodepro.applecommander.ui.UserPreferences;
import com.webcodepro.applecommander.ui.swt.util.BackgroundWork;
import com.webcodepro.applecommander.ui.swt.util.DiskImageLoader;
import com.webcodepro.applecommander.ui.swt.util.FileDrop;
import com.webcodepro.applecommander.ui.swt.util.ImageCanvas;
import com.webcodepro.applecommander.ui.swt.util.ImageManager;
import com.webcodepro.applecommander.ui.swt.util.RecentFiles;
import com.webcodepro.applecommander.ui.swt.wizard.comparedisks.CompareDisksWizard;
import com.webcodepro.applecommander.ui.swt.wizard.diskimage.DiskImageWizard;
import com.webcodepro.applecommander.util.Host;
import com.webcodepro.applecommander.util.TextBundle;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.DisposeEvent;
import org.eclipse.swt.events.SelectionAdapter;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.graphics.Cursor;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.eclipse.swt.events.SelectionListener.widgetSelectedAdapter;

/**
 * Main class for the SwtAppleCommander interface.
 * <p>
 * Date created: Oct 7, 2002 9:43:37 PM
 * @author Rob Greene
 */
public class SwtAppleCommander implements Listener {
	private Shell shell;
	private ToolBar toolBar;
	private final UserPreferences userPreferences = UserPreferences.getInstance();
	private final TextBundle textBundle = UiBundle.getInstance();
	private ImageCanvas imageCanvas;
	private static ImageManager imageManager;
	private int busyCount;
	private Menu recentMenu;

	/**
	 * Launch SwtAppleCommander.
	 */
	public static void main(String[] args) {
		new SwtAppleCommander().launch(args);
	}

	/**
	 * Launch SwtAppleCommander.
	 */
	public void launch(String[] args) {
	    Display.setAppName("AppleCommander");
	    Display.setAppVersion(AppleCommander.VERSION);
		Display display = new Display();
		display.setData("org.eclipse.swt.internal.theme.useSystemColors", true);
		launch(display, args);
	}
	
	/**
	 * Open a specific file. The image is read on a worker thread with a busy
	 * cursor showing; the window opens on the user-interface thread.
	 */
	public void open(String fullpath) {
		open(List.of(fullpath));
	}

	/**
	 * Open several files, each recognized disk image in its own window, as
	 * File &gt; Open does for one. The images are read on one worker thread with
	 * a busy cursor showing. A single file that does not open shows the usual
	 * message; when several were given, one message lists every file that did
	 * not open.
	 */
	public void open(List<String> fullpaths) {
		if (fullpaths.isEmpty()) {
			return;
		}
		Display display = Display.getCurrent();
		setBusy(display, true);
		BackgroundWork.start(BackgroundWork.uiThread(display),
				context -> DiskImageLoader.load(fullpaths),
				(result, canceled) -> {
			setBusy(display, false);
			showLoaded(result, fullpaths.size() == 1);
		}, error -> {
			setBusy(display, false);
			error.printStackTrace();
			showUnexpectedErrorMessage(String.join(", ", fullpaths));
		});
	}

	/**
	 * Open a window for each loaded image, remember it as recent, and report
	 * the files that did not open. Runs on the user-interface thread.
	 */
	private void showLoaded(DiskImageLoader.Result result, boolean single) {
		if (shell != null && shell.isDisposed()) {
			return;	// the application closed while the images loaded
		}
		List<String> failed = new ArrayList<>();
		for (DiskImageLoader.Loaded loaded : result.loaded()) {
			try {
				DiskWindow window = new DiskWindow(shell, loaded.disks(), imageManager);
				window.open();
				addRecentFile(loaded.path());
			} catch (Exception ex) {
				ex.printStackTrace();
				failed.add(loaded.path());
			}
		}
		for (DiskImageLoader.Unreadable unreadable : result.unreadable()) {
			unreadable.error().printStackTrace();
			failed.add(unreadable.path());
		}
		if (single) {
			result.unrecognized().forEach(this::showUnrecognizedDiskFormatMessage);
			failed.forEach(this::showUnexpectedErrorMessage);
		} else if (!result.unrecognized().isEmpty() || !failed.isEmpty()) {
			showNotOpenedMessage(result.unrecognized(), failed);
		}
	}

	/** Remember an opened image at the top of the recent list. */
	private void addRecentFile(String fullpath) {
		RecentFiles recent = RecentFiles.decode(userPreferences.getRecentFiles(), RecentFiles.DEFAULT_LIMIT);
		userPreferences.setRecentFiles(recent.add(fullpath).encode());
	}

	/**
	 * Show or clear the busy cursor on every open window while disk images load.
	 * Runs on the user-interface thread; nested opens keep the cursor until the last ends.
	 */
	private void setBusy(Display display, boolean busy) {
		busyCount += busy ? 1 : -1;
		if (busy && busyCount != 1 || !busy && busyCount != 0) {
			return;
		}
		Cursor cursor = busy ? display.getSystemCursor(SWT.CURSOR_WAIT) : null;
		for (Shell openShell : display.getShells()) {
			openShell.setCursor(cursor);
		}
	}
	
	/**
	 * Launch SwtAppleCommander with a given display.
	 * Primary motivation is getting S-Leak to work!
	 */
	public void launch(Display display) {
		launch(display, new String[0]);
	}

	/**
	 * Launch SwtAppleCommander with a given display, then open the given
	 * disk images from the main window.
	 */
	private void launch(Display display, String[] args) {
		imageManager = new ImageManager(display);
		SwtAppleCommander application = new SwtAppleCommander();
		Shell shell = application.open(display);
		shell.forceActive();
		if (args.length > 0) {
			display.asyncExec(() -> application.open(List.of(args)));
		}
		
		while (!shell.isDisposed()) {
			if (!display.readAndDispatch()) display.sleep();
		}
		
		UserPreferences.getInstance().save();
	}

	/**
	 * Constructor for SwtAppleCommander.
	 */
	public SwtAppleCommander() {
		super();
	}
	
	/**
	 * Opens the main program.
	 */
	protected Shell open(Display display) {		
		Display.setAppName(textBundle.get("SwtAppleCommander.AppleCommander"));
		// Find the system About menu on Mac OS X.
		// See https://www.eclipse.org/swt/R3_7/new_and_noteworthy.html#m6
		if (display.getSystemMenu() != null) {
			for (MenuItem item : display.getSystemMenu().getItems()) {
				if (item.getID() == SWT.ID_ABOUT) {
					item.addSelectionListener(widgetSelectedAdapter(e -> showAboutAppleCommander()));
				}
			}
		}
		shell = new Shell(display, SWT.BORDER | SWT.CLOSE | SWT.MIN | SWT.TITLE | SWT.RESIZE);
		shell.setText(textBundle.get("SwtAppleCommander.AppleCommander"));
		shell.setImage(imageManager.get(ImageManager.ICON_DISK));
		shell.addDisposeListener(this::dispose);

		GridLayout gridLayout = new GridLayout();
		gridLayout.horizontalSpacing = 10;
		gridLayout.verticalSpacing = 10;
		gridLayout.marginHeight = 5;
		gridLayout.marginWidth = 5;
		shell.setLayout(gridLayout);	

		GridData gridData = new GridData(GridData.FILL_HORIZONTAL);
		gridData.grabExcessHorizontalSpace = true;
		createToolBar(shell, gridData);
		
		gridData = new GridData();
		Image logoImage = imageManager.get(ImageManager.LOGO_APPLECOMMANDER);
		gridData.widthHint = logoImage.getImageData().width;
		gridData.heightHint = logoImage.getImageData().height;
		gridData.verticalAlignment = SWT.CENTER;
		gridData.horizontalAlignment = SWT.CENTER;
		imageCanvas = new ImageCanvas(shell, SWT.BORDER, logoImage, gridData);
		imageCanvas.addListener(SWT.KeyUp, this);
		imageCanvas.setFocus();

		// Disk images dropped anywhere on this window, or on a disk window, open.
		FileDrop.setHandler(shell, paths -> open(List.of(paths)));
		FileDrop.installAll(shell);
		
		shell.pack();
		shell.open();
		return shell;
	}

	/**
	 * Dispose of all shared resources.
	 */
	protected void dispose(DisposeEvent event) {
		imageCanvas.dispose();
		toolBar.dispose();
		imageManager.dispose();
        if (System.getProperty("os.name").startsWith("Mac OS X")) {
    		System.exit(0);
        }
	}
	
	/**
	 * Open a file.
	 */
	protected void openFile() {
		FileDialog fileDialog = new FileDialog(shell, SWT.OPEN);
		FilenameFilter[] fileFilters = FilenameFilter.getFilenameFilters();
		String[] names = new String[fileFilters.length];
		String[] extensions = new String[fileFilters.length];
		for (int i=0; i<fileFilters.length; i++) {
			names[i] = fileFilters[i].getNames();
			extensions[i] = makeExtensionCaseInsensitive(fileFilters[i].getExtensions());
		}
		fileDialog.setFilterNames(names);
		fileDialog.setFilterExtensions(extensions);
		fileDialog.setFilterPath(userPreferences.getDiskImageDirectory());
		fileDialog.setFilterIndex(0);
		String fullpath = fileDialog.open();
		
		if (fullpath != null) {
			userPreferences.setDiskImageDirectory(fileDialog.getFilterPath());
			open(fullpath);
		}
	}
	/**
	 * A quick change to any letter in the glob to be a regex of both the lower-case
	 * and upper-case letters.  For example, {@code *.dsk} converts to 
	 * {@code *.[dD][sS][kK]}. 
	 */
	protected String makeExtensionCaseInsensitive(String extension) {
	    if (Host.isWindows() || Host.isMacosx()) {
	        // Windows SWT does not support the regex and is case insensitive. Leave it as-is!
	        return extension;
	    }
		StringBuilder sb = new StringBuilder();
		for (char ch : extension.toCharArray()) {
			if (Character.isLetter(ch)) {
				sb.append("[");
				sb.append(Character.toLowerCase(ch));
				sb.append(Character.toUpperCase(ch));
				sb.append("]");
			} else {
				sb.append(ch);
			}
		}
		return sb.toString();
	}

	/**
	 * Displays the unrecognized disk format message.
	 * @param fullpath
	 */
	protected void showUnexpectedErrorMessage(String fullpath) {
		Shell finalShell = shell;
		MessageBox box = new MessageBox(finalShell, SWT.ICON_ERROR | SWT.OK);
		box.setText(textBundle.get("SwtAppleCommander.UnexpectedErrorTitle"));
		box.setMessage(
			  textBundle.format("SwtAppleCommander.UnexpectedErrorMessage",
			  		fullpath));
		box.open();
	}

	/**
	 * Displays one message for several files that did not open.
	 */
	protected void showNotOpenedMessage(List<String> unrecognized, List<String> failed) {
		StringBuilder message = new StringBuilder();
		if (!unrecognized.isEmpty()) {
			message.append("These files are not recognized disk images:\n");
			unrecognized.forEach(path -> message.append("  ").append(path).append('\n'));
		}
		if (!failed.isEmpty()) {
			if (!message.isEmpty()) {
				message.append('\n');
			}
			message.append("These files could not be read or opened:\n");
			failed.forEach(path -> message.append("  ").append(path).append('\n'));
		}
		MessageBox box = new MessageBox(shell, SWT.ICON_ERROR | SWT.OK);
		box.setText(textBundle.get("SwtAppleCommander.UnrecognizedFormatTitle"));
		box.setMessage(message.toString().stripTrailing());
		box.open();
	}

	/**
	 * Displays the unrecognized disk format message.
	 * @param fullpath
	 */
	protected void showUnrecognizedDiskFormatMessage(String fullpath) {
		Shell finalShell = shell;
		MessageBox box = new MessageBox(finalShell, SWT.ICON_ERROR | SWT.OK);
		box.setText(textBundle.get("SwtAppleCommander.UnrecognizedFormatTitle"));
		box.setMessage(
			  textBundle.format("SwtAppleCommander.UnrecognizedFormatMessage",
			  		fullpath));
		box.open();
	}

	/**
	 * Create a disk image.
	 */
	protected void createDiskImage() {
		DiskImageWizard wizard = new DiskImageWizard(shell, imageManager);
		wizard.open();
		if (wizard.isWizardCompleted()) {
			FormattedDisk[] disks = wizard.getFormattedDisks();
			DiskWindow window = new DiskWindow(shell, disks, imageManager);
			window.open();
			// Has to be after open because that's where the window is created!
			window.setNewDiskImage(true);
		}
	}

	/**
	 * Creates the toolbar.
	 */
	private void createToolBar(Shell shell, Object layoutData) {
		toolBar = new ToolBar(shell, SWT.FLAT);
		if (layoutData != null) toolBar.setLayoutData(layoutData);

		ToolItem item = new ToolItem(toolBar, SWT.DROP_DOWN);
		item.setImage(imageManager.get(ImageManager.ICON_OPEN_DISK_IMAGE));
		item.setText(textBundle.get("OpenButton"));
		item.setSelection(false);
		item.setToolTipText(textBundle.get("SwtAppleCommander.OpenDiskImageTooltip"));
		final ToolItem openItem = item;
		item.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				if (e.detail == SWT.ARROW) {
					showRecentMenu(openItem);
				} else {
					openFile();
				}
			}
		});
		item = new ToolItem(toolBar, SWT.SEPARATOR);

		item = new ToolItem(toolBar, SWT.PUSH);
		item.setImage(imageManager.get(ImageManager.ICON_NEW_DISK_IMAGE));
		item.setText(textBundle.get("CreateButton"));
		item.setToolTipText(textBundle.get("SwtAppleCommander.CreateDiskImageTooltip"));
		item.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				createDiskImage();
			}
		});
		item = new ToolItem(toolBar, SWT.SEPARATOR);

		item = new ToolItem(toolBar, SWT.PUSH);
		item.setImage(imageManager.get(ImageManager.ICON_COMPARE_DISKS));
		item.setText(textBundle.get("CompareButton"));
		item.setToolTipText(textBundle.get("SwtAppleCommander.CompareDiskImageTooltip"));
		item.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				compareDiskImages();
			}
		});
		item = new ToolItem(toolBar, SWT.SEPARATOR);

		item = new ToolItem(toolBar, SWT.PUSH);
		item.setImage(imageManager.get(ImageManager.ICON_SETTINGS));
		item.setText("Settings");
		item.setToolTipText("Modify application settings");
		item.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				showSettings();
			}
		});
		item = new ToolItem(toolBar, SWT.SEPARATOR);

		item = new ToolItem(toolBar, SWT.PUSH);
		item.setImage(imageManager.get(ImageManager.ICON_ABOUT_APPLECOMMANDER));
		item.setText(textBundle.get("AboutButton"));
		item.setToolTipText(textBundle.get("SwtAppleCommander.AboutTooltip"));
		item.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				showAboutAppleCommander();
			}
		});
		item = new ToolItem(toolBar, SWT.SEPARATOR);

		toolBar.pack();
	}
	
	/**
	 * Show the recently opened disk images under the Open item's arrow. Images
	 * that no longer exist are left out (and forgotten).
	 */
	private void showRecentMenu(ToolItem openItem) {
		RecentFiles stored = RecentFiles.decode(userPreferences.getRecentFiles(), RecentFiles.DEFAULT_LIMIT);
		RecentFiles recent = stored.existing();
		if (!recent.paths().equals(stored.paths())) {
			userPreferences.setRecentFiles(recent.encode());
		}
		// The previous menu is disposed here rather than when it hides, because its
		// selection event can arrive after the hide event.
		if (recentMenu != null && !recentMenu.isDisposed()) {
			recentMenu.dispose();
		}
		Menu menu = new Menu(shell, SWT.POP_UP);
		recentMenu = menu;
		if (recent.paths().isEmpty()) {
			MenuItem none = new MenuItem(menu, SWT.NONE);
			none.setText("No recent disk images");
			none.setEnabled(false);
		} else {
			int number = 1;
			for (String path : recent.paths()) {
				MenuItem menuItem = new MenuItem(menu, SWT.NONE);
				String name = Path.of(path).getFileName().toString().replace("&", "&&");
				menuItem.setText((number < 10 ? "&" + number + " " : "") + name);
				menuItem.setToolTipText(path);
				menuItem.addSelectionListener(widgetSelectedAdapter(e -> open(path)));
				number++;
			}
			new MenuItem(menu, SWT.SEPARATOR);
			MenuItem clear = new MenuItem(menu, SWT.NONE);
			clear.setText("Clear Recent List");
			clear.addSelectionListener(widgetSelectedAdapter(e ->
					userPreferences.setRecentFiles(RecentFiles.empty().encode())));
		}
		Rectangle bounds = openItem.getBounds();
		Point location = toolBar.toDisplay(bounds.x, bounds.y + bounds.height);
		menu.setLocation(location);
		menu.setVisible(true);
	}

	public void showAboutAppleCommander() {
		final Shell finalShell = shell;
		MessageBox box = new MessageBox(finalShell, SWT.ICON_INFORMATION | SWT.OK);
		box.setText(textBundle.get("SwtAppleCommander.AboutTitle"));
		box.setMessage( 
		  textBundle.format("SwtAppleCommander.AboutMessage",
		          AppleCommander.VERSION, textBundle.get("Copyright")));
		box.open();
	}

	public void handleEvent(Event event) {
		if (event.type == SWT.KeyUp && (event.stateMask & SWT.CTRL) != 0) {
			switch (event.character) {
				case 0x01:		// CTRL+A
					showAboutAppleCommander();
					break;
				case 0x03:		// CTRL+C
					createDiskImage();
					break;
				case 0x0f:		// CTRL+O
					openFile();
					break;
				case 0x05:		// CTRL+E
					compareDiskImages();
					break;
			}
		}		
	}

	/**
	 * Start the compare disks wizard.  The result of the comparison is actually
	 * shown in the wizard, so this code is real simple.
	 */	
	public void compareDiskImages() {
		CompareDisksWizard wizard = new CompareDisksWizard(shell, imageManager);
		wizard.open();
	}

	public void showSettings() {
		SettingsDialog dialog = new SettingsDialog(shell);
		dialog.open();
	}
}
