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
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.storage.FormattedDisk.FileColumnHeader;
import com.webcodepro.applecommander.storage.filters.*;
import com.webcodepro.applecommander.storage.os.cpm.CpmFormatDisk;
import com.webcodepro.applecommander.storage.os.dos33.DosFormatDisk;
import com.webcodepro.applecommander.storage.os.gutenberg.GutenbergFormatDisk;
import com.webcodepro.applecommander.storage.os.nakedos.NakedosFormatDisk;
import com.webcodepro.applecommander.storage.os.pascal.PascalFormatDisk;
import com.webcodepro.applecommander.storage.os.prodos.ProdosDiskSizeDoesNotMatchException;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import com.webcodepro.applecommander.storage.os.rdos.RdosFormatDisk;
import com.webcodepro.applecommander.ui.ImportSpecification;
import com.webcodepro.applecommander.ui.UiBundle;
import com.webcodepro.applecommander.ui.UserPreferences;
import com.webcodepro.applecommander.ui.swt.util.DropDownSelectionListener;
import com.webcodepro.applecommander.ui.swt.util.ImageManager;
import com.webcodepro.applecommander.ui.swt.util.FileCopier;
import com.webcodepro.applecommander.ui.swt.util.NameRules;
import com.webcodepro.applecommander.ui.swt.util.SwtUtil;
import com.webcodepro.applecommander.ui.swt.wizard.exportfile.ExportWizard;
import com.webcodepro.applecommander.ui.swt.wizard.importfile.ImportWizard;
import com.webcodepro.applecommander.util.AppleUtil;
import com.webcodepro.applecommander.util.Host;
import com.webcodepro.applecommander.util.StreamUtil;
import com.webcodepro.applecommander.util.TextBundle;
import org.applecommander.applesingle.AppleSingle;
import org.applecommander.device.*;
import org.applecommander.device.Device;
import org.applecommander.hint.Hint;
import org.applecommander.image.NibbleImage;
import org.applecommander.os.DiskCheck;
import org.applecommander.os.DiskOptimizer;
import org.applecommander.source.DataBufferSource;
import org.applecommander.source.Source;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.dnd.*;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.custom.SashForm;
import org.eclipse.swt.events.*;
import org.eclipse.swt.graphics.*;
import org.eclipse.swt.layout.*;
import org.eclipse.swt.printing.PrintDialog;
import org.eclipse.swt.printing.Printer;
import org.eclipse.swt.printing.PrinterData;
import org.eclipse.swt.widgets.*;

import java.io.*;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Build the Disk File tab for the Disk Window.
 * <p>
 * Date created: Nov 17, 2002 9:46:53 PM
 * @author Rob Greene
 *
 * Changed at: Dec 1, 2017
 * @author Lisias Toledo
 */
public class DiskExplorerTab {
	private static final char CTRL_D = 'D' - '@';
	private static final char CTRL_E = 'E' - '@';
	private static final char CTRL_I = 'I' - '@';
	private static final char CTRL_P = 'P' - '@';
	private static final char CTRL_S = 'S' - '@';
	private static final char CTRL_V = 'V' - '@';

	// These are given to us from DiskWindow	
	private final Shell shell;
	private final ImageManager imageManager;
	private final DiskWindow diskWindow;
	private final FormattedDisk[] disks;
	
	private SashForm sashForm;
	private Tree directoryTree;
	private Table fileTable;
	/** True while the file list is sorted by a column, so it is not in catalog order. */
	private boolean sortedByColumn;
	private ToolBar toolBar;
	private ToolItem standardFormatToolItem;
	private ToolItem nativeFormatToolItem;
	private ToolItem detailFormatToolItem;
	private ToolItem showDeletedFilesToolItem;
	private ToolItem exportToolItem;
	private ToolItem importToolItem;
	private ToolItem viewFileItem;
	private ToolItem printToolItem;
	private ToolItem deleteToolItem;
	private ToolItem saveToolItem;
	private ToolItem saveAsToolItem;
	private ToolItem changeOrderToolItem;
	private ToolItem checkDiskToolItem;
	private ToolItem optimizeDiskToolItem;
	private Menu changeImageOrderMenu;

	private final UserPreferences userPreferences = UserPreferences.getInstance();
	private final TextBundle textBundle = UiBundle.getInstance();
	private FileFilter fileFilter;
	private final GraphicsFileFilter graphicsFilter = new GraphicsFileFilter();
	private final AppleWorksWordProcessorFileFilter awpFilter = new AppleWorksWordProcessorFileFilter();
	private final GutenbergFileFilter gutenbergFilter = new GutenbergFileFilter();

	private int currentFormat = FormattedDisk.FILE_DISPLAY_STANDARD;
	private boolean formatChanged;
	private List<FileEntry> currentFileList;
	private final Map<Integer,int[]> columnWidths = new HashMap<>();
	private boolean showDeletedFiles;
	private boolean newDiskImage;

	/**
	 * Create the DISK INFO tab.
	 */
	public DiskExplorerTab(CTabFolder tabFolder, FormattedDisk[] disks, ImageManager imageManager, DiskWindow diskWindow) {
		this.disks = disks;
		this.shell = tabFolder.getShell();
		this.imageManager = imageManager;
		this.diskWindow = diskWindow;
		
		createFilesTab(tabFolder);
	}
	/**
	 * Dispose of resources.
	 */
	public void dispose() {
		sashForm.dispose();
		directoryTree.dispose();
		fileTable.dispose();
		standardFormatToolItem.dispose();
		nativeFormatToolItem.dispose();
		detailFormatToolItem.dispose();
		showDeletedFilesToolItem.dispose();
		exportToolItem.dispose();
		importToolItem.dispose();
		deleteToolItem.dispose();
		viewFileItem.dispose();
		toolBar.dispose();
		changeOrderToolItem.dispose();

		directoryTree = null;
		fileTable = null;
		currentFileList = null;
	}
	/**
	 * Create the FILES tab.
	 */
	protected void createFilesTab(CTabFolder tabFolder) {
		CTabItem ctabitem = new CTabItem(tabFolder, SWT.NULL);
		ctabitem.setText(textBundle.get("FilesTab")); //$NON-NLS-1$

		Composite composite = new Composite(tabFolder, SWT.NULL);
		ctabitem.setControl(composite);
		GridLayout gridLayout = new GridLayout(1, false);
		composite.setLayout(gridLayout);
		
		GridData gridData = new GridData(GridData.FILL_HORIZONTAL);
		createFileToolBar(composite, gridData);
		
		sashForm = new SashForm(composite, SWT.NONE);
		sashForm.setOrientation(SWT.HORIZONTAL);
		gridData = new GridData(GridData.FILL_BOTH);
		gridData.horizontalSpan = 2;
		sashForm.setLayoutData(gridData);

		directoryTree = new Tree(sashForm, SWT.SINGLE | SWT.BORDER);
		directoryTree.setMenu(createDirectoryPopupMenu());
		directoryTree.addSelectionListener(new SelectionListener() {
			/**
			 * Single-click handler.
			 */
			public void widgetSelected(SelectionEvent event) {
				try {
					changeCurrentFormat(getCurrentFormat()); // minor hack
				} catch (DiskException e) {
				    DiskExplorerTab.this.diskWindow.handle(e);
				}
			}
			/**
			 * Double-click handler.
			 */
			public void widgetDefaultSelected(SelectionEvent event) {
				Tree item = (Tree) event.getSource();
				TreeItem[] treeItem = item.getSelection();
				treeItem[0].setExpanded(!treeItem[0].getExpanded());
			}
		});
		directoryTree.addListener(SWT.KeyUp, createDirectoryKeyboardHandler());
		directoryTree.addListener(SWT.KeyUp, createToolbarCommandHandler());

		fileTable = new Table(sashForm, SWT.MULTI | SWT.FULL_SELECTION | SWT.BORDER);
		addDragAndDrop(fileTable);
		fileTable.setHeaderVisible(true);

		sashForm.setWeights(new int[] {1,2});

		for (int i=0; i<disks.length; i++) {
			TreeItem diskItem = new TreeItem(directoryTree, SWT.BORDER);
			diskItem.setText(disks[i].getDiskName());
			diskItem.setData(disks[i]);
			directoryTree.setSelection(new TreeItem[] { diskItem });

			if (disks[i].canHaveDirectories()) {
				try {
					Iterator<FileEntry> files = disks[i].getFiles().iterator();
					while (files.hasNext()) {
						FileEntry entry = (FileEntry) files.next();
						if (entry.isDirectory()) {
							TreeItem item = new TreeItem(diskItem, SWT.BORDER);
							item.setText(entry.getFilename());
							item.setData(entry);
							addDirectoriesToTree(item, (DirectoryEntry)entry);
						}
					}
	            } catch (DiskException e) {
	                this.diskWindow.handle(e);
	            }
			}
		}

		computeColumnWidths(FormattedDisk.FILE_DISPLAY_STANDARD);
		computeColumnWidths(FormattedDisk.FILE_DISPLAY_NATIVE);
		computeColumnWidths(FormattedDisk.FILE_DISPLAY_DETAIL);

		formatChanged = true;
		try {
			fillFileTable(disks[0].getFiles());
        } catch (DiskException e) {
            this.diskWindow.handle(e);
        }
		directoryTree.setSelection(new TreeItem[] { directoryTree.getItems()[0] });
	}
	/**
	 * Construct the popup menu for the directory table on the File tab.
	 * Using the first logical disk as the indicator for all logical disks.
	 */
	protected Menu createDirectoryPopupMenu() {
		Menu menu = new Menu(shell, SWT.POP_UP);
		
		MenuItem item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("ExpandMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				TreeItem[] treeItem = getDirectoryTree().getSelection();
				treeItem[0].setExpanded(true);
			}
		});
		item.setEnabled(disks[0].canHaveDirectories());

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("CollapseMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				TreeItem[] treeItem = getDirectoryTree().getSelection();
				treeItem[0].setExpanded(false);
			}
		});
		item.setEnabled(disks[0].canHaveDirectories());

		item = new MenuItem(menu, SWT.SEPARATOR);

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("ExpandAllMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				TreeItem[] treeItem = getDirectoryTree().getSelection();
				setDirectoryExpandedStates(treeItem[0], true);
			}
		});
		item.setEnabled(disks[0].canHaveDirectories());

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("CollapseAllMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				TreeItem[] treeItem = getDirectoryTree().getSelection();
				setDirectoryExpandedStates(treeItem[0], false);
			}
		});
		item.setEnabled(disks[0].canHaveDirectories());

		item = new MenuItem(menu, SWT.SEPARATOR);

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("CreateDirectoryMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				createDirectory();
			}
		});
		item.setEnabled(disks[0].canCreateDirectories());

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("RenameVolumeMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				renameVolume();
			}
		});
		item.setEnabled(NameRules.canRenameVolume(disks[0]));

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("StartupProgramMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				changeStartupProgram();
			}
		});
		item.setEnabled(disks[0] instanceof DosFormatDisk dos && dos.getStartupProgram().isPresent());

		item = new MenuItem(menu, SWT.SEPARATOR);

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("ImportMenuItem")); //$NON-NLS-1$
		item.setImage(imageManager.get(ImageManager.ICON_IMPORT_FILE));
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				try {
					importFiles();
	            } catch (DiskException e) {
	            	DiskExplorerTab.this.diskWindow.handle(e);
	            }
			}
		});
		item.setEnabled(disks[0].canCreateFile() && disks[0].canWriteFileData());

		return menu;
	}
	/**
	 * Construct the popup menu for the file table on the File tab.
	 */
	protected Menu createFilePopupMenu() {
		Menu menu = new Menu(shell, SWT.POP_UP);
		menu.addMenuListener(new MenuAdapter() {
			/**
			 * Toggle all sub-menu MenuItems to the proper state to reflect
			 * the current file extension chosen.
			 */
			public void menuShown(MenuEvent event) {
				Menu theMenu = (Menu) event.getSource();
				MenuItem[] subItems = theMenu.getItems();
				FileEntry fileEntry = getSelectedFileEntry();
				// View File
				subItems[0].setEnabled(getDisk(0).canReadFileData() 
					&& fileEntry != null && !fileEntry.isDeleted() 
					&& !fileEntry.isDirectory());
				subItems[1].setEnabled(getDisk(0).canReadFileData() 
					&& fileEntry != null && !fileEntry.isDeleted() 
					&& !fileEntry.isDirectory());
				// Export File
				subItems[3].setEnabled(getDisk(0).canReadFileData()
					&& fileEntry != null && !fileEntry.isDeleted()
					&& !fileEntry.isDirectory());
				subItems[4].setEnabled(getDisk(0).canReadFileData()
					&& fileEntry != null && !fileEntry.isDeleted()
					&& !fileEntry.isDirectory());
				// Delete File
				subItems[6].setEnabled(getDisk(0).canDeleteFile()
					&& fileEntry != null && !fileEntry.isDeleted());
				// Rename File
				subItems[7].setEnabled(getDisk(0).canCreateFile()
					&& fileEntry != null && !fileEntry.isDeleted());
				// Move Up, Move Down (catalog order)
				boolean canMove = canReorderShownDirectory() && fileEntry != null && !fileEntry.isDeleted();
				subItems[8].setEnabled(canMove);
				subItems[9].setEnabled(canMove);
			}
		});
		
		MenuItem item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("ViewWizardMenuItem")); //$NON-NLS-1$
		item.setAccelerator(SWT.CTRL+'V');
		item.setImage(imageManager.get(ImageManager.ICON_VIEW_FILE));
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				try {
					viewFile(null);
	            } catch (DiskException e) {
	            	DiskExplorerTab.this.diskWindow.handle(e);
	            }
			}
		});
	
		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("ViewAsMenuItem")); //$NON-NLS-1$
		item.setMenu(createFileViewMenu(SWT.DROP_DOWN));
	
		item = new MenuItem(menu, SWT.SEPARATOR);
	
		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("ExportWizardMenuItem")); //$NON-NLS-1$
		item.setAccelerator(SWT.CTRL+'E');
		item.setImage(imageManager.get(ImageManager.ICON_EXPORT_FILE));
		item.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent e) {
				exportFileWizard();
			}
		});
	
		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("ExportAsMenuItem")); //$NON-NLS-1$
		item.setMenu(createFileExportMenu(SWT.DROP_DOWN));
	
		item = new MenuItem(menu, SWT.SEPARATOR);
	
		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("DeleteMenuItem")); //$NON-NLS-1$
		item.setAccelerator(SWT.CTRL+'D');
		item.setImage(imageManager.get(ImageManager.ICON_DELETE_FILE));
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				deleteFile();
			}
		});

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("RenameFileMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				renameFile();
			}
		});

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("MoveUpMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				moveSelected(-1);
			}
		});

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("MoveDownMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				moveSelected(1);
			}
		});

		return menu;
	}

	/** The directory selected in the tree (a disk is its own root directory). */
	private DirectoryEntry getSelectedDirectory() {
		TreeItem[] selection = directoryTree.getSelection();
		Object data = selection.length > 0 ? selection[0].getData() : null;
		return data instanceof DirectoryEntry directory ? directory : disks[0];
	}

	/** Refresh the file list and the Save button after a change to the disk. */
	private void afterNameChange() {
		try {
			changeCurrentFormat(currentFormat);
		} catch (DiskException e) {
			diskWindow.handle(e);
		}
		saveToolItem.setEnabled(true);
	}

	/** Ask for a name and create a directory in the directory selected in the tree. */
	protected void createDirectory() {
		DirectoryEntry directory = getSelectedDirectory();
		FormattedDisk disk = directory.getFormattedDisk();
		String typed = SwtUtil.askForName(shell, textBundle.get("CreateDirectoryTitle"), //$NON-NLS-1$
				textBundle.get("CreateDirectoryPrompt"), ""); //$NON-NLS-1$ //$NON-NLS-2$
		if (typed == null) return;
		try {
			String name = NameRules.fileName(disk, typed).orElse(null);
			if (name == null) return;
			if (NameRules.existing(directory, name, null).isPresent()) {
				SwtUtil.showErrorDialog(shell, textBundle.get("CreateDirectoryTitle"), //$NON-NLS-1$
						textBundle.format("NameExistsMessage", name)); //$NON-NLS-1$
				return;
			}
			DirectoryEntry created = directory.createDirectory(name);
			TreeItem parentItem = directoryTree.getSelection().length > 0
					? directoryTree.getSelection()[0] : directoryTree.getItems()[0];
			TreeItem item = new TreeItem(parentItem, SWT.BORDER);
			item.setText(((FileEntry) created).getFilename());
			item.setData(created);
			parentItem.setExpanded(true);
			afterNameChange();
		} catch (DiskException | RuntimeException e) {
			SwtUtil.showErrorDialog(shell, textBundle.get("CreateDirectoryTitle"), e.getMessage()); //$NON-NLS-1$
		}
	}

	/** Ask for a new volume name for the disk selected in the tree (ProDOS and Pascal), or a DOS 3.3 volume number. */
	protected void renameVolume() {
		FormattedDisk disk = getSelectedDirectory().getFormattedDisk();
		if (!NameRules.canRenameVolume(disk)) return;
		boolean dos = disk instanceof DosFormatDisk;
		String typed = SwtUtil.askForName(shell, textBundle.get("RenameVolumeTitle"), //$NON-NLS-1$
				textBundle.get(dos ? "RenameVolumeDosPrompt" : "RenameVolumePrompt"), //$NON-NLS-1$ //$NON-NLS-2$
				dos ? Integer.toString(((DosFormatDisk) disk).getVolumeNumber()) : disk.getDiskName().replace("/", "")); //$NON-NLS-1$ //$NON-NLS-2$
		if (typed == null) return;
		String name = NameRules.volumeName(disk, typed).orElse(null);
		if (name == null) return;
		try {
			disk.setDiskName(name);
		} catch (IllegalArgumentException e) {
			SwtUtil.showErrorDialog(shell, textBundle.get("RenameVolumeTitle"), e.getMessage()); //$NON-NLS-1$
			return;
		}
		for (TreeItem item : directoryTree.getItems()) {
			if (item.getData() == disk) item.setText(disk.getDiskName());
		}
		afterNameChange();
	}

	/** Ask for the program a DOS 3.3 disk runs when it boots (the name given to INIT). */
	protected void changeStartupProgram() {
		if (!(getSelectedDirectory().getFormattedDisk() instanceof DosFormatDisk disk)) return;
		String current = disk.getStartupProgram().orElse(null);
		if (current == null) return;
		String typed = SwtUtil.askForName(shell, textBundle.get("StartupProgramTitle"), //$NON-NLS-1$
				textBundle.get("StartupProgramPrompt"), current); //$NON-NLS-1$
		if (typed == null || typed.isBlank()) return;
		disk.setStartupProgram(typed);
		afterNameChange();
	}

	/** Ask for a new name for the file selected in the file list. */
	protected void renameFile() {
		FileEntry fileEntry = getSelectedFileEntry();
		if (fileEntry == null) return;
		DirectoryEntry directory = getSelectedDirectory();
		FormattedDisk disk = fileEntry.getFormattedDisk();
		String typed = SwtUtil.askForName(shell, textBundle.get("RenameFileTitle"), //$NON-NLS-1$
				textBundle.format("RenameFilePrompt", fileEntry.getFilename().trim()), //$NON-NLS-1$
				fileEntry.getFilename().trim());
		if (typed == null) return;
		try {
			String name = NameRules.fileName(disk, typed).orElse(null);
			if (name == null || name.equals(fileEntry.getFilename().trim())) return;
			if (NameRules.existing(directory, name, fileEntry).isPresent()) {
				SwtUtil.showErrorDialog(shell, textBundle.get("RenameFileTitle"), //$NON-NLS-1$
						textBundle.format("NameExistsMessage", name)); //$NON-NLS-1$
				return;
			}
			fileEntry.setFilename(name);
			if (fileEntry.isDirectory()) {
				renameTreeItem(directoryTree.getItems(), fileEntry);
			}
			afterNameChange();
		} catch (DiskException | RuntimeException e) {
			SwtUtil.showErrorDialog(shell, textBundle.get("RenameFileTitle"), e.getMessage()); //$NON-NLS-1$
		}
	}

	private void renameTreeItem(TreeItem[] items, FileEntry entry) {
		for (TreeItem item : items) {
			if (item.getData() == entry) {
				item.setText(entry.getFilename());
				return;
			}
			renameTreeItem(item.getItems(), entry);
		}
	}
	/**
	 * Construct the popup menu for the view as right-click option.
	 */
	protected Menu createFileViewMenu(int style) {
		Menu menu = new Menu(shell, style);
		
		MenuItem item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ViewAsTextMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				try {
					viewFile(TextFileFilter.class);
	            } catch (DiskException e) {
	            	DiskExplorerTab.this.diskWindow.handle(e);
	            }
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ViewAsGraphicsMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				try {
					viewFile(GraphicsFileFilter.class);
	            } catch (DiskException e) {
	            	DiskExplorerTab.this.diskWindow.handle(e);
	            }
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText("View disk image...");
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				try {
					FileEntry fileEntry = getSelectedFileEntry();
					Source originalSource = new FileEntrySource(fileEntry);
					Source source = Sources.create(originalSource).orElseThrow();
					DiskFactory.Context ctx = Disks.inspect(source);
					if (!ctx.disks.isEmpty()) {
						DiskWindow diskWindow = new DiskWindow(shell, ctx.disks.toArray(new FormattedDisk[0]), imageManager);
						diskWindow.open();
					} else {
						throw new DiskUnrecognizedException(fileEntry.getFilename());
					}
				} catch (Exception e) {
					DiskExplorerTab.this.diskWindow.handle(e);
				}
			}
		});
		
		return menu;
	}
	/**
	 * Construct the popup menu for the export button on the toolbar.
	 */
	protected Menu createFileExportMenu(int style) {
		Menu menu = new Menu(shell, style);
		
		MenuItem item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsRawDiskDataMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(null);
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsBinaryMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new BinaryFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsApplesoftBasicMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new ApplesoftFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsIntegerBasicMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new IntegerBasicFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsBusinessBASICMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new BusinessBASICFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsAsciiTextMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new TextFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsFormattedAssemblyMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new AssemblySourceFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsPascalTextMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new PascalTextFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("GutenbergRenderingMenuItem")); //$NON-NLS-1$
		Menu subMenu2 = new Menu(shell, SWT.DROP_DOWN);
		item.setMenu(subMenu2);
		item = new MenuItem(subMenu2, SWT.NONE);
		item.setText(textBundle.get("WordProcessorRenderAsTextMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate rendering style.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGutenbergFilter().selectTextRendering();
				setFileFilter(getGutenbergFilter());
				exportFile(null);
			}
		});
		item = new MenuItem(subMenu2, SWT.NONE);
		item.setText(textBundle.get("WordProcessorRenderAsHtmlMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate rendering style.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGutenbergFilter().selectHtmlRendering();
				setFileFilter(getGutenbergFilter());
				exportFile(null);
			}
		});
		item = new MenuItem(subMenu2, SWT.NONE);
		item.setText(textBundle.get("WordProcessorRenderAsRtfMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate rendering style.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGutenbergFilter().selectRtfRendering();
				setFileFilter(getGutenbergFilter());
				exportFile(null);
			}
		});
		
		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsAppleWorksSpreadsheetFileMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new AppleWorksSpreadSheetFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsAppleWorksDatabaseFileMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(new AppleWorksDataBaseFileFilter());
				exportFile(null);
			}
		});

		item = new MenuItem(menu, SWT.SEPARATOR);

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsAppleWorksWordProcessorFileMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(getAwpFilter());
				exportFile(null);
			}
		});
		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("WordProcessorRenderingMenuItem")); //$NON-NLS-1$
		Menu subMenu = new Menu(shell, SWT.DROP_DOWN);
		item.setMenu(subMenu);
		subMenu.addMenuListener(new MenuAdapter() {
			/**
			 * Toggle all sub-menu MenuItems to the proper state to reflect
			 * the current file extension chosen.
			 */
			public void menuShown(MenuEvent event) {
				Menu theMenu = (Menu) event.getSource();
				MenuItem[] subItems = theMenu.getItems();
				subItems[0].setSelection(getAwpFilter().isTextRendering());
				subItems[1].setSelection(getAwpFilter().isHtmlRendering());
				subItems[2].setSelection(getAwpFilter().isRtfRendering());
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("WordProcessorRenderAsTextMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate rendering style.
			 */
			public void widgetSelected(SelectionEvent event) {
				getAwpFilter().selectTextRendering();
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("WordProcessorRenderAsHtmlMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate rendering style.
			 */
			public void widgetSelected(SelectionEvent event) {
				getAwpFilter().selectHtmlRendering();
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("WordProcessorRenderAsRtfMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate rendering style.
			 */
			public void widgetSelected(SelectionEvent event) {
				getAwpFilter().selectRtfRendering();
			}
		});
		
		item = new MenuItem(menu, SWT.SEPARATOR);

		item = new MenuItem(menu, SWT.NONE);
		item.setText(textBundle.get("ExportAsGraphicsMenuItem")); //$NON-NLS-1$
		item.setEnabled(GraphicsFileFilter.isCodecAvailable());
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
				setFileFilter(getGraphicsFilter());
				exportFile(null);
			}
		});
		
		// Add graphics mode
		item = new MenuItem(menu, SWT.CASCADE);
		item.setText(textBundle.get("ExportGraphicsModeMenuItem")); //$NON-NLS-1$
		item.setEnabled(GraphicsFileFilter.isCodecAvailable());
		subMenu = new Menu(shell, SWT.DROP_DOWN);
		item.setMenu(subMenu);
		subMenu.addMenuListener(new MenuAdapter() {
			/**
			 * Toggle all sub-menu MenuItems to the proper state to reflect
			 * the current file extension chosen.
			 */
			public void menuShown(MenuEvent event) {
				Menu theMenu = (Menu) event.getSource();
				MenuItem[] subItems = theMenu.getItems();
				subItems[0].setSelection(getGraphicsFilter().isHiresBlackAndWhiteMode());
				subItems[1].setSelection(getGraphicsFilter().isHiresColorMode());
				subItems[2].setSelection(getGraphicsFilter().isDoubleHiresBlackAndWhiteMode());
				subItems[3].setSelection(getGraphicsFilter().isDoubleHiresColorMode());
				subItems[4].setSelection(getGraphicsFilter().isSuperHires16Mode());
				subItems[5].setSelection(getGraphicsFilter().isSuperHires3200Mode());
				subItems[6].setSelection(getGraphicsFilter().isQuickDraw2Icon());
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("ExportGraphicsAsHiresBlackAndWhiteMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate graphics mode.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGraphicsFilter().setMode(GraphicsFileFilter.MODE_HGR_BLACK_AND_WHITE);
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("ExportGraphicsAsHiresColorMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate graphics mode.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGraphicsFilter().setMode(GraphicsFileFilter.MODE_HGR_COLOR);
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("ExportGraphicsAsDoubleHiresBlackAndWhiteMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate graphics mode.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGraphicsFilter().setMode(GraphicsFileFilter.MODE_DHR_BLACK_AND_WHITE);
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("ExportGraphicsAsDoubleHiresColorMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate graphics mode.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGraphicsFilter().setMode(GraphicsFileFilter.MODE_DHR_COLOR);
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("ExportGraphicsAsSuperHiresMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate graphics mode.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGraphicsFilter().setMode(GraphicsFileFilter.MODE_SHR_16);
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("ExportGraphicsAsSuperHires3200ColorMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate graphics mode.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGraphicsFilter().setMode(GraphicsFileFilter.MODE_SHR_3200);
			}
		});
		item = new MenuItem(subMenu, SWT.RADIO);
		item.setText(textBundle.get("ExportGraphicsAsQuickDraw2IconMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			/**
			 * Set the appropriate graphics mode.
			 */
			public void widgetSelected(SelectionEvent event) {
				getGraphicsFilter().setMode(GraphicsFileFilter.MODE_QUICKDRAW2_ICON);
			}
		});
		
		// Add graphics formats, if any are defined.
		String[] formats = GraphicsFileFilter.getFileExtensions();
		if (formats != null && formats.length > 0) {
			item = new MenuItem(menu, SWT.CASCADE);
			item.setText(textBundle.get("ExportGraphicsFormatMenuItem")); //$NON-NLS-1$
			item.setEnabled(GraphicsFileFilter.isCodecAvailable());
			subMenu = new Menu(shell, SWT.DROP_DOWN);
			item.setMenu(subMenu);
			subMenu.addMenuListener(new MenuAdapter() {
				/**
				 * Toggle all sub-menu MenuItems to the proper state to reflect
				 * the current file extension chosen.
				 */
				public void menuShown(MenuEvent event) {
					Menu theMenu = (Menu) event.getSource();
					MenuItem[] subItems = theMenu.getItems();
					for (int i=0; i<subItems.length; i++) {
						subItems[i].setSelection(subItems[i].getText().
							equals(getGraphicsFilter().getExtension()));
					}
				}
			});
			// Add all graphics formats...
			for (int i=0; i<formats.length; i++) {
				item = new MenuItem(subMenu, SWT.RADIO);
				item.setText(formats[i]);
				item.addSelectionListener(new SelectionAdapter() {
					/**
					 * Set the file extension to use.
					 */
					public void widgetSelected(SelectionEvent event) {
						MenuItem menuItem = (MenuItem) event.getSource();
						getGraphicsFilter().setExtension(menuItem.getText());
					}
				});
			}
		}
		
		return menu;
	}	
	/**
	 * Change the "expanded" state of the node.
	 */
	protected void setDirectoryExpandedStates(TreeItem treeItem, boolean expand) {
		treeItem.setExpanded(expand);
		TreeItem[] treeItems = treeItem.getItems();
		for (int i=0; i<treeItems.length; i++) {
			setDirectoryExpandedStates(treeItems[i], expand);
		}
	}
	/**
	 * Pre-compute column widths for the file tab.
	 * These can and are over-ridden by user sizing.
	 */
	protected void computeColumnWidths(int format) {
		List<FileColumnHeader> headers = disks[0].getFileColumnHeaders(format);
		int[] headerWidths = new int[headers.size()];
		GC gc = new GC(shell);
		for (int i=0; i<headers.size(); i++) {
			FileColumnHeader header = (FileColumnHeader) headers.get(i);
			if (header.getTitle().length() >= header.getMaximumWidth()) {
				headerWidths[i] = gc.stringExtent(header.getTitle()).x + 
					2 * gc.stringExtent(textBundle.get("WidestCharacter")).x;  //$NON-NLS-1$
			} else {
				headerWidths[i] = gc.stringExtent(
						textBundle.get("WidestCharacter")).x  //$NON-NLS-1$
						* header.getMaximumWidth();
			}
		}
		gc.dispose();
		gc = null;
		columnWidths.put(Integer.valueOf(format), headerWidths);
	}
	/**
	 * Preserve the column widths.
	 */
	protected void preserveColumnWidths() {
		TableColumn[] columns = fileTable.getColumns();
		int[] widths = new int[columns.length];
		for (int i=0; i<columns.length; i++) {
			widths[i] = columns[i].getWidth();
		}
		columnWidths.put(Integer.valueOf(currentFormat), widths);
	}
	/**
	 * Display files in the fileTable.
	 */
	protected void fillFileTable(List<FileEntry> fileList) {
		sortedByColumn = false;
		int[] weights = sashForm.getWeights();

		if (formatChanged) {
			fileTable.dispose();
			fileTable = new Table(sashForm, SWT.MULTI | SWT.FULL_SELECTION | SWT.BORDER);
			addDragAndDrop(fileTable);
			fileTable.addListener(SWT.KeyUp, createFileKeyboardHandler());
			fileTable.addListener(SWT.KeyUp, createToolbarCommandHandler());
			fileTable.setHeaderVisible(true);
			fileTable.setMenu(createFilePopupMenu());
			fileTable.addSelectionListener(new SelectionListener() {
				/**
				 * Single-click handler.
				 */
				public void widgetSelected(SelectionEvent event) {
					getImportToolItem().setEnabled(getDisk(0).canCreateFile() && getDisk(0).canWriteFileData());
					if (getFileTable().getSelectionCount() > 0) {
						getExportToolItem().setEnabled(getDisk(0).canReadFileData());
						getDeleteToolItem().setEnabled(getDisk(0).canDeleteFile());
						getViewFileToolItem().setEnabled(true);
					} else {
						getExportToolItem().setEnabled(false);
						getDeleteToolItem().setEnabled(false);
						getViewFileToolItem().setEnabled(false);
					}
				}
				/**
				 * Double-click handler.
				 */
				public void widgetDefaultSelected(SelectionEvent event) {
					try {
						viewFile(null);
		            } catch (DiskException e) {
		            	DiskExplorerTab.this.diskWindow.handle(e);
		            }
				}
			});
			TableColumn column = null;
			List<FileColumnHeader> headers = disks[0].getFileColumnHeaders(currentFormat);
			int[] widths = (int[])columnWidths.get(Integer.valueOf(currentFormat));
			for (int i=0; i<headers.size(); i++) {
				FileColumnHeader header = (FileColumnHeader) headers.get(i);
				int align = header.isCenterAlign() ? SWT.CENTER :
					header.isLeftAlign() ? SWT.LEFT : SWT.RIGHT;
				column = new TableColumn(fileTable, align);
				column.setText(header.getTitle());
				column.setWidth(widths[i]);
				final int columnIndex = i;
				column.addSelectionListener(new SelectionAdapter() {		
					public void widgetSelected(SelectionEvent e) {
						sortFileTable(columnIndex);
					}
				});
			}
		} else {
			fileTable.removeAll();
		}

		for (FileEntry entry : fileList) {
			if (showDeletedFiles || !entry.isDeleted()) {
				TableItem item = new TableItem(fileTable, 0);
				List<String> data = entry.getFileColumnData(currentFormat);
				for (int i=0; i<data.size(); i++) {
					item.setText(i, (String)data.get(i));
				}
				item.setData(entry);
			}
		}
		
		sashForm.setWeights(weights);
		formatChanged = false;
		currentFileList = fileList;

		// disable all file-level operations:
		exportToolItem.setEnabled(false);
		deleteToolItem.setEnabled(false);
		viewFileItem.setEnabled(false);
	}
	/**
	 * Open up the Export Wizard dialog box.
	 */
	protected void exportFileWizard() {
		// Get a sugeseted filter, if possible:
		FileEntry fileEntry = getSelectedFileEntry();
		if (fileEntry != null) {
			fileFilter = fileEntry.getSuggestedFilter();
		}
		// Start wizard:
		ExportWizard wizard = new ExportWizard(shell, 
			imageManager, fileEntry.getFormattedDisk());
		wizard.setFileFilter(fileFilter);
		wizard.setDirectory(userPreferences.getExportDirectory());
		wizard.open();
		if (wizard.isWizardCompleted()) {
			fileFilter = wizard.getFileFilter();
			String exportDirectory = wizard.getDirectory();
			exportFile(exportDirectory);
		}
	}
	/**
	 * Export all selected files.
	 */
	protected void exportFile(String directory) {
		boolean promptForIndividualFiles = (directory == null);
		TableItem[] selection = fileTable.getSelection();
		for (int i=0; i<selection.length; i++) {
			TableItem tableItem = selection[i];
			FileEntry fileEntry = (FileEntry) tableItem.getData();
			String filename = null;
			if (promptForIndividualFiles) {
				FileDialog fileDialog = new FileDialog(shell, SWT.SAVE);
				fileDialog.setFilterPath(userPreferences.getExportDirectory());
				if (fileFilter != null) {
					fileDialog.setFileName(fileFilter.getSuggestedFileName(fileEntry));
				} else {
					fileDialog.setFileName(fileEntry.getFilename());
				}
				filename = fileDialog.open();
				directory = fileDialog.getFilterPath();
			} else if (fileFilter != null) {
				filename = directory + File.separator + AppleUtil.
					getNiceFilename(fileFilter.getSuggestedFileName(fileEntry));
			} else {
				filename = directory + File.separator + AppleUtil.
					getNiceFilename(fileEntry.getFilename());
			}
			if (filename != null) {
				userPreferences.setExportDirectory(directory);
				try {
					File file = new File(filename);
					if (file.exists()) {
						int answer = SwtUtil.showYesNoDialog(shell, 
								textBundle.get("FileExistsTitle"), //$NON-NLS-1$
								textBundle.format("FileExistsMessage", filename)); //$NON-NLS-1$
						if (answer == SWT.NO) {
							return; // do not overwrite file
						}
					}
					byte[] data = null;
					if (fileFilter != null) {
						data = fileFilter.filter(fileEntry);
					} else {
						data = fileEntry.getFormattedDisk().getFileData(fileEntry);
					}
					OutputStream outputStream = new FileOutputStream(file);
					outputStream.write(data);
					outputStream.close();
				} catch (Exception ex) {
					String errorMessage = ex.getMessage();
					if (errorMessage == null) {
						errorMessage = ex.getClass().getName();
					}
					int answer = SwtUtil.showOkCancelErrorDialog(shell,
							textBundle.get("ExportErrorTitle"), //$NON-NLS-1$
							textBundle.format("ExportErrorMessage",  //$NON-NLS-1$
									filename, errorMessage));
					if (answer == SWT.CANCEL) break;	// break out of loop
				}
			}
		}
	}
	/**
	 * Delete the currently selected files.
	 */
	protected void deleteFile() {
		TableItem[] selection = fileTable.getSelection();

		String message = (selection.length > 1) ?
				textBundle.get("DeletePromptMultipleFiles") : //$NON-NLS-1$
				textBundle.get("DeletePromptSingleFile") //$NON-NLS-1$
				+ textBundle.get("DeletePromptTrailer"); //$NON-NLS-1$
		int answer = SwtUtil.showYesNoDialog(shell,
				textBundle.get("DeletePromptTitle"), //$NON-NLS-1$
				message);
		if (answer == SWT.YES) {
			for (int i=0; i<selection.length; i++) {
				TableItem tableItem = selection[i];
				FileEntry fileEntry = (FileEntry) tableItem.getData();
				fileEntry.delete();
			}
			fillFileTable(currentFileList);
			saveToolItem.setEnabled(true);
		}
	}
	/**
	 * Start the import wizard and import the selected files.
	 * @throws DiskException
	 */
	protected void importFiles() throws DiskException {
		//FIXME: This code has become really ugly!
		TreeItem treeItem = directoryTree.getSelection()[0];
		DirectoryEntry directory = (DirectoryEntry) treeItem.getData();
		ImportWizard wizard = new ImportWizard(shell,
			imageManager, directory.getFormattedDisk());
		wizard.open();
		if (wizard.isWizardCompleted()) {
			Shell dialog = null;
			try {
				List<ImportSpecification> specs = wizard.getImportSpecifications();
				// Progress meter for import wizard:
				dialog = new Shell(shell, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
				dialog.setText(textBundle.get("ImportingFilesTitle")); //$NON-NLS-1$
				GridLayout layout = new GridLayout();
				layout.horizontalSpacing = 5;
				layout.makeColumnsEqualWidth = false;
				layout.marginHeight = 5;
				layout.marginWidth = 5;
				layout.numColumns = 2;
				layout.verticalSpacing = 5;
				dialog.setLayout(layout);
				Label label = new Label(dialog, SWT.NONE);
				label.setText(textBundle.get("ImportingFilesProcessingLabel")); //$NON-NLS-1$
				Label countLabel = new Label(dialog, SWT.NONE);
				GridData gridData = new GridData();
				gridData.widthHint = 300;
				countLabel.setLayoutData(gridData);
				label = new Label(dialog, SWT.NONE);
				label.setText(textBundle.get("ImportingFilesFilenameLabel")); //$NON-NLS-1$
				Label nameLabel = new Label(dialog, SWT.NONE);
				gridData = new GridData();
				gridData.widthHint = 300;
				nameLabel.setLayoutData(gridData);
				gridData = new GridData(GridData.FILL_HORIZONTAL);
				gridData.horizontalSpan = 2;
				gridData.grabExcessHorizontalSpace = true;
				ProgressBar progressBar = new ProgressBar(dialog, SWT.NONE);
				progressBar.setLayoutData(gridData);
				progressBar.setMinimum(0);
				progressBar.setMaximum(specs.size());
				dialog.pack();
				SwtUtil.center(shell, dialog);
				dialog.open();
				// begin the import:
				for (int i=0; i<specs.size(); i++) {
					ImportSpecification spec = 
						(ImportSpecification) specs.get(i);
					countLabel.setText(textBundle.format("FileNofM", //$NON-NLS-1$
							i+1, specs.size()));
					nameLabel.setText(spec.getSourceFilename());
					progressBar.setSelection(i);
					byte[] fileData = null;
					if (spec.hasFileData()) {
						fileData = spec.getFileData();
					} else {
						ByteArrayOutputStream buffer = new ByteArrayOutputStream();
						InputStream input =  new FileInputStream(spec.getSourceFilename());
						StreamUtil.copy(input, buffer);
						fileData = buffer.toByteArray();
					}
					FileEntry fileEntry = directory.createFile();
					fileEntry.setFilename(spec.getTargetFilename());
					fileEntry.setFiletype(spec.getFiletype());
					if (spec.isRawFileImport()) {
						disks[0].setFileData(fileEntry, fileData);
					} else {
						if (AppleSingle.test(fileData)) {
							AppleSingle as = AppleSingle.read(fileData);
							fileData = as.getDataFork();
						}
						if (fileEntry.needsAddress()) {
							fileEntry.setAddress(spec.getAddress());
						}
						try {
							fileEntry.setFileData(fileData);
						} catch (ProdosDiskSizeDoesNotMatchException ex) {
							int answer = SwtUtil.showYesNoDialog(shell,
									textBundle.get("ResizeDiskTitle"), //$NON-NLS-1$
									textBundle.get("ResizeDiskMessage")); //$NON-NLS-1$
							if (answer == SWT.YES) {
								ProdosFormatDisk prodosDisk = (ProdosFormatDisk) 
									fileEntry.getFormattedDisk();
								prodosDisk.resizeDiskImage();
								fileEntry.setFileData(fileData);
							}
						}
					}
				}
			} catch (Exception ex) {
				SwtUtil.showErrorDialog(shell,
						textBundle.get("ImportErrorTitle"), //$NON-NLS-1$
						textBundle.format("ImportErrorMessage", ex.getMessage())); //$NON-NLS-1$
			}
			dialog.close();
			dialog.dispose();
			changeCurrentFormat(currentFormat);
			saveToolItem.setEnabled(true);
		}
	}
	/**
	 * Sort the file table by the specified columnIndex.
	 */
	protected void sortFileTable(int columnIndex) {
		Collections.sort(currentFileList, new FileEntryComparator(columnIndex, currentFormat));
		fillFileTable(currentFileList);
		sortedByColumn = true;
	}
	/**
	 * Helper function for building fileTree.
	 * @throws DiskException
	 */
	protected void addDirectoriesToTree(TreeItem directoryItem, DirectoryEntry directoryEntry) throws DiskException {
	    for (final FileEntry entry : directoryEntry.getFiles()) {
			if (entry.isDirectory()) {
				TreeItem item = new TreeItem(directoryItem, SWT.BORDER);
				item.setText(entry.getFilename());
				item.setData(entry);
				addDirectoriesToTree(item, (DirectoryEntry)entry);
			}
		}
	}
	/**
	 * Creates the FILE tab toolbar.
	 */
	private void createFileToolBar(Composite composite, Object layoutData) {
		toolBar = new ToolBar(composite, SWT.FLAT);
		toolBar.addListener(SWT.KeyUp, createToolbarCommandHandler());
		if (layoutData != null) toolBar.setLayoutData(layoutData);

		standardFormatToolItem = new ToolItem(toolBar, SWT.RADIO);
		standardFormatToolItem.setImage(imageManager.get(ImageManager.ICON_STANDARD_FILE_VIEW));
		standardFormatToolItem.setText(textBundle.get("StandardViewToolItem")); //$NON-NLS-1$
		standardFormatToolItem.setToolTipText(textBundle.get("StandardViewHoverText")); //$NON-NLS-1$
		standardFormatToolItem.setSelection(true);
		standardFormatToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent event) {
				try {
					changeCurrentFormat(FormattedDisk.FILE_DISPLAY_STANDARD);
	            } catch (DiskException e) {
	            	DiskExplorerTab.this.diskWindow.handle(e);
	            }
			}
		});
		nativeFormatToolItem = new ToolItem(toolBar, SWT.RADIO);
		nativeFormatToolItem.setImage(imageManager.get(ImageManager.ICON_NATIVE_FILE_VIEW));
		nativeFormatToolItem.setText(textBundle.get("NativeViewToolItem")); //$NON-NLS-1$
		nativeFormatToolItem.setToolTipText(textBundle.get("NativeViewHoverText")); //$NON-NLS-1$
		nativeFormatToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent event) {
				try {
					changeCurrentFormat(FormattedDisk.FILE_DISPLAY_NATIVE);
	            } catch (DiskException e) {
	            	DiskExplorerTab.this.diskWindow.handle(e);
	            }
			}
		});
		detailFormatToolItem = new ToolItem(toolBar, SWT.RADIO);
		detailFormatToolItem.setImage(imageManager.get(ImageManager.ICON_DETAIL_FILE_VIEW));
		detailFormatToolItem.setText(textBundle.get("DetailViewToolItem")); //$NON-NLS-1$
		detailFormatToolItem.setToolTipText(textBundle.get("DetailViewHoverText")); //$NON-NLS-1$
		detailFormatToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent event) {
				try {
					changeCurrentFormat(FormattedDisk.FILE_DISPLAY_DETAIL);
	            } catch (DiskException e) {
	            	DiskExplorerTab.this.diskWindow.handle(e);
	            }
			}
		});

		new ToolItem(toolBar, SWT.SEPARATOR);

		showDeletedFilesToolItem = new ToolItem(toolBar, SWT.CHECK);
		showDeletedFilesToolItem.setImage(imageManager.get(ImageManager.ICON_SHOW_DELETED_FILES));
		showDeletedFilesToolItem.setText(textBundle.get("ShowDeletedFilesToolItem")); //$NON-NLS-1$
		showDeletedFilesToolItem.setToolTipText(textBundle.get("ShowDeletedFilesHoverText")); //$NON-NLS-1$
		showDeletedFilesToolItem.setEnabled(disks[0].supportsDeletedFiles());
		showDeletedFilesToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				ToolItem toolItem = (ToolItem) e.getSource();	// show deleted files
				setShowDeletedFiles(toolItem.getSelection());
				fillFileTable(getCurrentFileList());
			}
		});
		
		new ToolItem(toolBar, SWT.SEPARATOR);

		importToolItem = new ToolItem(toolBar, SWT.PUSH);
		importToolItem.setImage(imageManager.get(ImageManager.ICON_IMPORT_FILE));
		importToolItem.setText(textBundle.get("ImportWizardToolItem")); //$NON-NLS-1$
		importToolItem.setToolTipText(textBundle.get("ImportWizardHoverText")); //$NON-NLS-1$
		importToolItem.setEnabled(disks[0].canCreateFile() && disks[0].canWriteFileData());
		importToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent event) {
				try {
					importFiles();
	            } catch (DiskException e) {
	            	DiskExplorerTab.this.diskWindow.handle(e);
	            }
			}
		});

		exportToolItem = new ToolItem(toolBar, SWT.DROP_DOWN);
		exportToolItem.setImage(imageManager.get(ImageManager.ICON_EXPORT_FILE));
		exportToolItem.setText(textBundle.get("ExportWizardToolItem")); //$NON-NLS-1$
		exportToolItem.setToolTipText(textBundle.get("ExportWizardHoverText")); //$NON-NLS-1$
		exportToolItem.setEnabled(false);
		exportToolItem.addSelectionListener(
			new DropDownSelectionListener(createFileExportMenu(SWT.NONE)));
		exportToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent event) {
				if (event.detail != SWT.ARROW) {
					exportFileWizard();
				}
			}
		});
		
		new ToolItem(toolBar, SWT.SEPARATOR);

		viewFileItem = new ToolItem(toolBar, SWT.PUSH);
		viewFileItem.setImage(imageManager.get(ImageManager.ICON_VIEW_FILE));
		viewFileItem.setText(textBundle.get("ViewFileToolItem")); //$NON-NLS-1$
		viewFileItem.setToolTipText(textBundle.get("ViewFileHoverText")); //$NON-NLS-1$
		viewFileItem.setEnabled(false);
		viewFileItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent event) {
				if (event.detail != SWT.ARROW) { 
					try {
						viewFile(null);
		            } catch (DiskException e) {
		            	DiskExplorerTab.this.diskWindow.handle(e);
		            }
				}
			}
		});
		printToolItem = new ToolItem(toolBar, SWT.PUSH);
		printToolItem.setImage(imageManager.get(ImageManager.ICON_PRINT_FILE));
		printToolItem.setText(textBundle.get("PrintButton")); //$NON-NLS-1$
		printToolItem.setToolTipText(textBundle.get("PrintDirectoryHoverText")); //$NON-NLS-1$
		printToolItem.setEnabled(true);
		printToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent event) {
				if (event.detail != SWT.ARROW) {
					print();
				}
			}
		});
		
		new ToolItem(toolBar, SWT.SEPARATOR);

		deleteToolItem = new ToolItem(toolBar, SWT.PUSH);
		deleteToolItem.setImage(imageManager.get(ImageManager.ICON_DELETE_FILE));
		deleteToolItem.setText(textBundle.get("DeleteFileToolItem")); //$NON-NLS-1$
		deleteToolItem.setToolTipText(textBundle.get("DeleteFileHoverText")); //$NON-NLS-1$
		deleteToolItem.setEnabled(false);
		deleteToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				deleteFile();
			}
		});
		
		new ToolItem(toolBar, SWT.SEPARATOR);

		changeOrderToolItem = new ToolItem(toolBar, SWT.DROP_DOWN);
		changeOrderToolItem.setImage(imageManager.get(ImageManager.ICON_CHANGE_IMAGE_ORDER));
		changeOrderToolItem.setText(textBundle.get("ChangeDiskOrderToolItem")); //$NON-NLS-1$
		changeOrderToolItem.setToolTipText(textBundle.get("ChangeDiskOrderHoverText")); //$NON-NLS-1$
		changeOrderToolItem.setEnabled(disks[0].getSource().isApproxEQ(DiskConstants.APPLE_140KB_DISK));
		changeOrderToolItem.addSelectionListener(
			new DropDownSelectionListener(getChangeImageOrderMenu()));
		changeOrderToolItem.addSelectionListener(new SelectionAdapter () {
			/** 
			 * Whenever the button is clicked, force the menu to be shown
			 */
			public void widgetSelected(SelectionEvent event) {
				ToolItem toolItem = (ToolItem) event.getSource(); // change order tool item
				Rectangle rect = toolItem.getBounds();
				Point pt = new Point(rect.x, rect.y + rect.height);
				pt = getToolBar().toDisplay(pt);
				getChangeImageOrderMenu().setLocation(pt.x, pt.y);
				getChangeImageOrderMenu().setVisible(true);
			}
		});

		new ToolItem(toolBar, SWT.SEPARATOR);

		checkDiskToolItem = new ToolItem(toolBar, SWT.PUSH);
		checkDiskToolItem.setImage(imageManager.get(ImageManager.ICON_HEALTH_CHECK));
		checkDiskToolItem.setText("Check Disk");
		checkDiskToolItem.setToolTipText("Check disk for errors.");
		// Handle the combo disk setup that split across OSes.
		checkDiskToolItem.setEnabled(false);
		for (FormattedDisk disk : disks) {
			if (disk.get(DiskCheck.class).isPresent()) checkDiskToolItem.setEnabled(true);
		}
		checkDiskToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
                try {
                    checkDisk();
                } catch (Exception ex) {
                    showError(ex);
                }
            }
		});

		optimizeDiskToolItem = new ToolItem(toolBar, SWT.PUSH);
		optimizeDiskToolItem.setImage(imageManager.get(ImageManager.ICON_DISK_OPTIMIZE));
		optimizeDiskToolItem.setText("Optimize");
		optimizeDiskToolItem.setToolTipText("Optimize disk.");
		optimizeDiskToolItem.setEnabled(false);
		for (FormattedDisk disk : disks) {
			if (disk.get(DiskOptimizer.class).isPresent()) optimizeDiskToolItem.setEnabled(true);
		}
		optimizeDiskToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				try {
					optimizeDisk();
				} catch (Exception ex) {
					showError(ex);
				}
			}
		});

		new ToolItem(toolBar, SWT.SEPARATOR);

		saveToolItem = new ToolItem(toolBar, SWT.PUSH);
		saveToolItem.setImage(imageManager.get(ImageManager.ICON_SAVE_DISK_IMAGE));
		saveToolItem.setText(textBundle.get("SaveDiskImageToolItem")); //$NON-NLS-1$
		saveToolItem.setToolTipText(textBundle.get("SaveDiskImageHoverText")); //$NON-NLS-1$
		saveToolItem.setEnabled(disks[0].hasChanged());	// same physical disk
		saveToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				save();
			}
		});

		saveAsToolItem = new ToolItem(toolBar, SWT.PUSH);
		saveAsToolItem.setImage(imageManager.get(ImageManager.ICON_SAVE_DISK_IMAGE_AS));
		saveAsToolItem.setText(textBundle.get("SaveDiskImageAsToolItem")); //$NON-NLS-1$
		saveAsToolItem.setToolTipText(textBundle.get("SaveDiskImageAsHoverText")); //$NON-NLS-1$
		saveAsToolItem.setEnabled(true);	// We can always Save As...
		saveAsToolItem.addSelectionListener(new SelectionAdapter () {
			public void widgetSelected(SelectionEvent e) {
				saveAs();
			}
		});

		toolBar.pack();
	}
	/**
	 * Change the current format and refresh the display.
	 * @throws DiskException
	 */
	protected void changeCurrentFormat(int newFormat) throws DiskException {
		TreeItem selection = directoryTree.getSelection()[0];
		Object data = selection.getData();
		DirectoryEntry directory = (DirectoryEntry) data;
		List<FileEntry> fileList = directory.getFiles();
		
		formatChanged = (currentFormat != newFormat);
		if (formatChanged || !fileList.equals(currentFileList)) {
			preserveColumnWidths();	// must be done before assigning newFormat
			currentFormat = newFormat;
			fillFileTable(fileList);

			// Ensure that the control buttons are set appropriately.
			// Primarily required for keyboard interface.
			standardFormatToolItem.setSelection(
				currentFormat == FormattedDisk.FILE_DISPLAY_STANDARD);
			nativeFormatToolItem.setSelection(
				currentFormat == FormattedDisk.FILE_DISPLAY_NATIVE);
			detailFormatToolItem.setSelection(
				currentFormat == FormattedDisk.FILE_DISPLAY_DETAIL);
		}
	}
	/**
	 * Set new image flag. Intended for external control based on how the image was setup.
	 */
	public void setNewDiskImage(boolean newDiskImage) {
		this.newDiskImage = newDiskImage;
	}
	/**
	 * Handle SaveAs.
	 */
	protected void saveAs() {
		FileDialog fileDialog = new FileDialog(shell, SWT.SAVE);
		fileDialog.setFilterPath(userPreferences.getSaveDirectory());
		fileDialog.setFileName(Host.getFileName(disks[0].getFilename()));
		fileDialog.setText(textBundle.get("SaveDiskImageAsPrompt")); //$NON-NLS-1$
		String fullpath = fileDialog.open();
		if (fileDialog.getFilterPath() != null) {
		    userPreferences.setSaveDirectory(fileDialog.getFilterPath());
		}
		if (fullpath == null) {
			return;	// user pressed cancel
		}
		try {
			disks[0].saveAs(fullpath);
			newDiskImage = false;
			diskWindow.setStandardWindowTitle();
			saveToolItem.setEnabled(disks[0].hasChanged());
		} catch (IOException ex) {
			showSaveError(ex);
		}
	}
	/**
	 * Handle save.
	 * If this is the first time a disk has been saved (a new image),
	 * default to the SaveAs behavior.
	 */
	protected void save() {
		try {
			if (newDiskImage) {
				saveAs();	// no directory -> assume a new/unsaved image
				return;
			}
			userPreferences.createBackupStrategy().backup(disks[0].getFilename());
			disks[0].save();
			saveToolItem.setEnabled(disks[0].hasChanged());
		} catch (IOException ex) {
			showSaveError(ex);
		}
	}
	protected void showError(Throwable t) {
		// Locate root error message
		while (t.getCause() != null) {
			t = t.getCause();
		}
		String errorMessage = t.getMessage();
		if (errorMessage == null) {
			errorMessage = t.getClass().getName();
		}
		MessageBox box = new MessageBox(shell, SWT.ICON_ERROR | SWT.CLOSE);
		box.setText("An unexpected error occurred!");
		box.setMessage(errorMessage);
		box.open();
	}
	/**
	 * Display the Save error dialog box.
	 * @see #save
	 * @see #saveAs
	 */
	protected void showSaveError(IOException ex) {
		Shell finalShell = shell;
		String errorMessage = ex.getMessage();
		if (errorMessage == null) {
			errorMessage = ex.getClass().getName();
		}
		MessageBox box = new MessageBox(finalShell, 
			SWT.ICON_ERROR | SWT.CLOSE);
		box.setText(textBundle.get("SaveDiskImageErrorTitle")); //$NON-NLS-1$
		box.setMessage(textBundle.format("SaveDiskImageErrorMessage", //$NON-NLS-1$
				getDisk(0).getFilename(), errorMessage));
		box.open();
	}
	/**
	 * Create the keyboard handler for the directory pane.
	 * These are keys that are <em>only</em> active in the directory
	 * viewer.  See createToolbarCommandHandler for the general application
	 * keyboard handler.  
	 * @see #createToolbarCommandHandler
	 */
	private Listener createDirectoryKeyboardHandler() {
		return new Listener() {
			public void handleEvent(Event event) {
				if (event.type == SWT.KeyUp) {
					TreeItem[] treeItem = null;
					if ((event.stateMask & SWT.CTRL) != 0) {
						switch (event.character) {
							case '-':
								treeItem = getDirectoryTree().getSelection();
								setDirectoryExpandedStates(treeItem[0], false);
								break;
							case '+':
								treeItem = getDirectoryTree().getSelection();
								setDirectoryExpandedStates(treeItem[0], true);
								break;
						}
					} else {	// assume no control and no alt
						switch (event.character) {
							case '-':
								treeItem = getDirectoryTree().getSelection();
								treeItem[0].setExpanded(false);
								break;
							case '+':
								treeItem = getDirectoryTree().getSelection();
								treeItem[0].setExpanded(true);
								break;
						}
					}
				}
			}		
		};
	}
	/**
	 * Open up the view file window for the currently selected file.
	 * @throws DiskException
	 */
	protected void viewFile(Class<? extends FileFilter> fileFilterClass) throws DiskException {
		FileEntry fileEntry = getSelectedFileEntry();
		if (fileEntry.isDeleted()) {
			SwtUtil.showErrorDialog(shell, textBundle.get("DeleteFileErrorTitle"), //$NON-NLS-1$
				textBundle.get("DeleteFileErrorMessage")); //$NON-NLS-1$
		} else if (fileEntry.isDirectory()) {
			TreeItem item = findDirectoryItem(directoryTree.getSelection()[0].getItems(), fileEntry.getFilename(), 1, 0);
			if (item != null) {
				directoryTree.showItem(item);
				directoryTree.setSelection(new TreeItem[] { item });
				changeCurrentFormat(currentFormat);		// minor hack
			}
		} else {	// Assuming a normal file!
			FileViewerWindow window = null;
			FileFilter fileFilter = null;
			try {
			    Constructor<? extends FileFilter> constructor = fileFilterClass.getConstructor();
				fileFilter = constructor.newInstance();
			} catch (NullPointerException ex) {
				// This is expected
			} catch (InstantiationException | IllegalAccessException | NoSuchMethodException | SecurityException |
                     IllegalArgumentException | InvocationTargetException e) {
				SwtUtil.showSystemErrorDialog(shell, e);
			}
            if (fileFilter != null) {
				window = new FileViewerWindow(shell, fileEntry, imageManager, fileFilter);
			} else if (fileEntry.getFilename().toLowerCase().endsWith(".shk")
				    || fileEntry.getFilename().toLowerCase().endsWith(".sdk")) {
                Source shkSource = new FileEntrySource(fileEntry, Hint.PRODOS_BLOCK_ORDER);
                Source source = Sources.create(shkSource).orElseThrow();
                DiskFactory.Context ctx = Disks.inspect(source);
                if (!ctx.disks.isEmpty()) {
                    DiskWindow diskWindow = new DiskWindow(shell, ctx.disks.toArray(new FormattedDisk[0]), imageManager);
                    diskWindow.open();
                    return;
                }
			}
            if (window == null) {
                window = new FileViewerWindow(shell, fileEntry, imageManager);
            }
			try {
				window.open();
			} catch (Throwable t) {
				showError(t);
			}
		}
	}
	/**
	 * Locate a named item in the directory tree.
	 */
	protected TreeItem findDirectoryItem(TreeItem[] treeItems, String name, int maxDepth, int currentDepth) {
		if (maxDepth == currentDepth) return null;
		for (int i=0; i<treeItems.length; i++) {
			if (name.equals(treeItems[i].getText())) {
				return treeItems[i];
			} else if (treeItems[i].getItems() != null) {
				TreeItem item = findDirectoryItem(treeItems[i].getItems(), name, maxDepth, currentDepth+1);
				if (item != null) {
					return item;
				}
			}
		}
		return null;
	}
	/**
	 * Create the keyboard handler for the file pane.
	 * These are keys that are <em>only</em> active in the file
	 * viewer.  See createToolbarCommandHandler for the general application
	 * keyboard handler.  
	 * @see #createToolbarCommandHandler
	 */
	private Listener createFileKeyboardHandler() {
		return new Listener() {
			public void handleEvent(Event event) {
				FileEntry fileEntry = getSelectedFileEntry();
				if (fileEntry != null && event.type == SWT.KeyUp && (event.stateMask & SWT.CTRL) != 0) {
					try { 
						switch (event.character) {
							case CTRL_D:	// Delete file
								if (getDeleteToolItem().isEnabled()) {
									deleteFile();
								}
								break;
							case CTRL_E:	// Export Wizard
								exportFileWizard();
								break;
							case CTRL_V:	// View file
								viewFile(null);
								break;
						}
					} catch (DiskException e) {
						DiskExplorerTab.this.diskWindow.handle(e);
		            }
				}
			}
		};
	}
	/**
	 * The toolbar command handler contains the global toolbar
	 * actions.  This does not include file-specific actions.
	 * The intent is that the listener is then added to multiple
	 * visual components (i.e., the file listing as well as the
	 * directory listing).
	 */
	private Listener createToolbarCommandHandler() {
		return new Listener() {
			public void handleEvent(Event event) {
				if (event.type == SWT.KeyUp) {
					if ((event.stateMask & SWT.CTRL) != 0) {	// CTRL key held
						if ((event.stateMask & SWT.SHIFT) != 0) {	// SHIFT key held
							switch (event.character) {
								case CTRL_S:	// Save As...
									saveAs();
									break;
							}
						} else {
							try {
								switch (event.character) {
									case CTRL_I:	// Import Wizard
										importFiles();
										break;
									case CTRL_P:	// Print...
										print();
										break;
									case CTRL_S:	// Save
										if (getSaveToolItem().isEnabled()) {
											save();
										}
										break;
								}
				            } catch (DiskException e) {
				            	DiskExplorerTab.this.diskWindow.handle(e);
				            }
						}
					} else {	// No CTRL key
					    if ((event.stateMask & SWT.ALT) != SWT.ALT) {    // Ignore ALT key combinations like alt-F4!
							try {
								switch (event.keyCode) {
									case SWT.F2:    // Standard file display
										changeCurrentFormat(FormattedDisk.FILE_DISPLAY_STANDARD);
										break;
									case SWT.F3:    // Native file display
										changeCurrentFormat(FormattedDisk.FILE_DISPLAY_NATIVE);
										break;
									case SWT.F4:    // Detail file display
										changeCurrentFormat(FormattedDisk.FILE_DISPLAY_DETAIL);
										break;
									case SWT.F5:    // Show deleted files
										setShowDeletedFiles(!getShowDeletedFilesToolItem().getSelection());
										getShowDeletedFilesToolItem().setSelection(isShowDeletedFiles());
										fillFileTable(getCurrentFileList());
										break;
									case SWT.DEL:	// Delete current file
										FileEntry fileEntry = getSelectedFileEntry();
										if (getDisk(0).canDeleteFile()
												&& fileEntry != null && !fileEntry.isDeleted()) {
											deleteFile();
										}
										break;
								}
							} catch (DiskException e) {
								DiskExplorerTab.this.diskWindow.handle(e);
							}
						}
					}
				}
			}
		};
	}
	/**
	 * Get the currently selected FileEntry.  Note that this
	 * can return null if there are none selected.  Also, if there
	 * are multiple files selected, this is not complete.
	 */
	protected FileEntry getSelectedFileEntry() {
		FileEntry fileEntry = null;
		if (fileTable.getSelectionIndex() >= 0) {
			fileEntry = (FileEntry) fileTable.getItem(fileTable.getSelectionIndex()).getData();
		}
		return fileEntry;
	}

	/** The files being dragged from a disk window of this program, and the directory they came from. */
	private static List<FileEntry> draggedFiles = List.of();
	private static DirectoryEntry dragSourceDirectory;

	/**
	 * Drag files out of the file list (to another disk window, which copies them, or to the
	 * desktop, which gets their data), and drop files into it (from another disk window, or
	 * from the desktop, which imports them). Files go into the directory selected in the tree.
	 */
	private void addDragAndDrop(Table table) {
		Transfer[] transfers = { DiskFilesTransfer.INSTANCE, FileTransfer.getInstance() };
		DragSource source = new DragSource(table, DND.DROP_COPY | DND.DROP_MOVE);
		source.setTransfer(transfers);
		source.addDragListener(new DragSourceAdapter() {
			public void dragStart(DragSourceEvent event) {
				List<FileEntry> files = new ArrayList<>();
				for (TableItem item : table.getSelection()) {
					files.add((FileEntry) item.getData());
				}
				event.doit = !files.isEmpty() && getDisk(0).canReadFileData();
				if (event.doit) {
					draggedFiles = files;
					dragSourceDirectory = getSelectedDirectory();
				}
			}
			public void dragSetData(DragSourceEvent event) {
				if (DiskFilesTransfer.INSTANCE.isSupportedType(event.dataType)) {
					event.data = DiskFilesTransfer.TOKEN;
				} else if (FileTransfer.getInstance().isSupportedType(event.dataType)) {
					event.data = exportForDesktop(draggedFiles);
				}
			}
			public void dragFinished(DragSourceEvent event) {
				draggedFiles = List.of();
				dragSourceDirectory = null;
			}
		});
		// Alt+Up and Alt+Down move the selected entries in the catalog order.
		table.addListener(SWT.KeyDown, event -> {
			if ((event.stateMask & SWT.ALT) != 0 && (event.keyCode == SWT.ARROW_UP || event.keyCode == SWT.ARROW_DOWN)) {
				moveSelected(event.keyCode == SWT.ARROW_UP ? -1 : 1);
				event.doit = false;
			}
		});
		DropTarget target = new DropTarget(table, DND.DROP_COPY | DND.DROP_MOVE | DND.DROP_DEFAULT);
		target.setTransfer(transfers);
		target.addDropListener(new DropTargetAdapter() {
			public void dragEnter(DropTargetEvent event) {
				dropDetail(event);
			}
			public void dragOver(DropTargetEvent event) {
				dropDetail(event);
			}
			public void dragOperationChanged(DropTargetEvent event) {
				dropDetail(event);
			}
			public void drop(DropTargetEvent event) {
				dropFiles(event);
			}
		});
	}

	/** Show what a drop here would do: reorder (a line where the files go), copy, or nothing. */
	private void dropDetail(DropTargetEvent event) {
		if (isReorderDrag(event)) {
			event.detail = DND.DROP_MOVE;
			event.feedback = DND.FEEDBACK_INSERT_BEFORE | DND.FEEDBACK_SCROLL;
		} else {
			event.detail = canDrop(event) ? DND.DROP_COPY : DND.DROP_NONE;
			event.feedback = DND.FEEDBACK_SCROLL;
		}
	}

	/** True when files dragged from this list are over it again, and its order can change. */
	private boolean isReorderDrag(DropTargetEvent event) {
		return DiskFilesTransfer.INSTANCE.isSupportedType(event.currentDataType)
				&& !draggedFiles.isEmpty() && dragSourceDirectory == getSelectedDirectory()
				&& canReorderShownDirectory();
	}

	/** True when the directory shown can be put in another order and is listed in catalog order. */
	private boolean canReorderShownDirectory() {
		return !sortedByColumn && DirectoryOrder.canReorder(getSelectedDirectory());
	}

	/** How many listed entries (deleted ones left out) come before a row; null (past the last row) counts them all. */
	private int namesBefore(TableItem item) {
		int end = item == null ? fileTable.getItemCount() : fileTable.indexOf(item);
		if (end < 0) end = fileTable.getItemCount();
		int count = 0;
		for (int i = 0; i < end; i++) {
			if (!((FileEntry) fileTable.getItem(i).getData()).isDeleted()) count++;
		}
		return count;
	}

	private static List<String> namesOf(List<FileEntry> files) {
		List<String> names = new ArrayList<>();
		for (FileEntry file : files) {
			if (!file.isDeleted()) names.add(file.getFilename().trim());
		}
		return names;
	}

	/** Move the selected entries one place up (-1) or down (+1) in the catalog. */
	protected void moveSelected(int direction) {
		if (!canReorderShownDirectory()) return;
		List<FileEntry> selected = new ArrayList<>();
		for (TableItem item : fileTable.getSelection()) selected.add((FileEntry) item.getData());
		try {
			DirectoryEntry directory = getSelectedDirectory();
			reorder(directory, namesOf(selected), DirectoryOrder.step(DirectoryOrder.names(directory), namesOf(selected), direction));
		} catch (DiskException e) {
			diskWindow.handle(e);
		}
	}

	/** Put the directory in a new order, reload the list and select the moved entries again. */
	private void reorder(DirectoryEntry directory, List<String> moved, List<String> order) throws DiskException {
		if (moved.isEmpty() || order.equals(DirectoryOrder.names(directory))) return;
		try {
			DirectoryOrder.apply(directory, order);
		} catch (IllegalArgumentException e) {
			SwtUtil.showErrorDialog(shell, textBundle.get("ReorderErrorTitle"), e.getMessage()); //$NON-NLS-1$
			return;
		}
		afterNameChange();
		List<Integer> indexes = new ArrayList<>();
		for (int i = 0; i < fileTable.getItemCount(); i++) {
			FileEntry entry = (FileEntry) fileTable.getItem(i).getData();
			if (!entry.isDeleted() && moved.stream().anyMatch(n -> n.equalsIgnoreCase(entry.getFilename().trim()))) indexes.add(i);
		}
		fileTable.setSelection(indexes.stream().mapToInt(Integer::intValue).toArray());
	}

	private boolean canDrop(DropTargetEvent event) {
		FormattedDisk disk = getSelectedDirectory().getFormattedDisk();
		if (!disk.canCreateFile() || !disk.canWriteFileData()) return false;
		if (DiskFilesTransfer.INSTANCE.isSupportedType(event.currentDataType)) {
			// Not onto the directory the files came from.
			return !draggedFiles.isEmpty() && dragSourceDirectory != getSelectedDirectory();
		}
		return FileTransfer.getInstance().isSupportedType(event.currentDataType);
	}

	private void dropFiles(DropTargetEvent event) {
		DirectoryEntry directory = getSelectedDirectory();
		try {
			FileCopier.Result result;
			if (isReorderDrag(event)) {
				List<String> moved = namesOf(draggedFiles);
				reorder(directory, moved, DirectoryOrder.moved(DirectoryOrder.names(directory), moved,
						namesBefore(event.item instanceof TableItem row ? row : null)));
				return;
			}
			if (DiskFilesTransfer.INSTANCE.isSupportedType(event.currentDataType)) {
				if (draggedFiles.isEmpty() || dragSourceDirectory == directory) return;
				result = FileCopier.copy(directory, draggedFiles);
			} else if (event.data instanceof String[] names) {
				List<java.nio.file.Path> paths = new ArrayList<>();
				for (String name : names) paths.add(java.nio.file.Path.of(name));
				result = FileCopier.importFiles(directory, paths);
			} else {
				return;
			}
			if (!result.copied().isEmpty()) {
				afterNameChange();
			}
			if (!result.skipped().isEmpty()) {
				SwtUtil.showErrorDialog(shell, textBundle.get("DropSkippedTitle"), //$NON-NLS-1$
						textBundle.format("DropSkippedMessage", String.join(", ", result.skipped()))); //$NON-NLS-1$ //$NON-NLS-2$
			}
			if (!result.typeChanges().isEmpty()) {
				SwtUtil.showErrorDialog(shell, textBundle.get("DropTypesChangedTitle"), //$NON-NLS-1$
						textBundle.format("DropTypesChangedMessage", String.join("\n", result.typeChanges()))); //$NON-NLS-1$ //$NON-NLS-2$
			}
		} catch (Exception e) {
			afterNameChange();
			SwtUtil.showErrorDialog(shell, textBundle.get("DropErrorTitle"), //$NON-NLS-1$
					textBundle.format("ImportErrorMessage", String.valueOf(e.getMessage()))); //$NON-NLS-1$
		}
	}

	/** Write the dragged files' data to a temporary folder for the desktop; folders are left out. */
	private String[] exportForDesktop(List<FileEntry> files) {
		List<String> paths = new ArrayList<>();
		try {
			java.nio.file.Path folder = java.nio.file.Files.createTempDirectory("AppleCommander-drag-");
			folder.toFile().deleteOnExit();
			for (FileEntry file : files) {
				if (file.isDirectory() || file.isDeleted()) continue;
				String name = file.getFilename().trim().replaceAll("[\\\\/:*?\"<>|]", "_");
				if (name.isEmpty()) name = "FILE";
				java.nio.file.Path path = folder.resolve(name);
				for (int n = 2; java.nio.file.Files.exists(path); n++) path = folder.resolve(name + " (" + n + ")");
				java.nio.file.Files.write(path, file.getFileData());
				path.toFile().deleteOnExit();
				paths.add(path.toString());
			}
		} catch (java.io.IOException e) {
			SwtUtil.showErrorDialog(shell, textBundle.get("DropErrorTitle"), e.getMessage()); //$NON-NLS-1$
		}
		return paths.toArray(new String[0]);
	}

	/** Marks a drag of files from a disk window of this program; the files themselves stay in {@link #draggedFiles}. */
	private static final class DiskFilesTransfer extends ByteArrayTransfer {
		static final DiskFilesTransfer INSTANCE = new DiskFilesTransfer();
		static final String TOKEN = "files"; //$NON-NLS-1$
		private static final String TYPE_NAME = "application/x-applecommander-swt-files"; //$NON-NLS-1$
		private static final int TYPE_ID = registerType(TYPE_NAME);

		protected String[] getTypeNames() {
			return new String[] { TYPE_NAME };
		}
		protected int[] getTypeIds() {
			return new int[] { TYPE_ID };
		}
		protected void javaToNative(Object object, TransferData transferData) {
			super.javaToNative(TOKEN.getBytes(java.nio.charset.StandardCharsets.US_ASCII), transferData);
		}
		protected Object nativeToJava(TransferData transferData) {
			Object bytes = super.nativeToJava(transferData);
			return bytes == null ? null : TOKEN;
		}
	}
	/**
	 * Internal class that controls printing of a file listing.
	 */
	private class Printing implements Runnable {
		private final Printer printer;
		private int y;
		private int x;
		private Rectangle clientArea;
		private GC gc;
		private List<FileColumnHeader> fileHeaders;
		private int[] printColumnWidths;
		private int[] printColumnPosition;
		private Font normalFont;
		private Font headerFont;
		private String filename;
		private int page = 1;
		private int dpiY;
		private int dpiX;
		public Printing(Printer printer) {
			this.printer = printer;
		}
		public void run() {
			if (printer.startJob(getDisk(0).getFilename())) {
				clientArea = printer.getClientArea();
				dpiY = printer.getDPI().y;
				dpiX = printer.getDPI().x;
				// Setup 1" margin:
				Rectangle trim = printer.computeTrim(0, 0, 0, 0);
				clientArea.x = dpiX + trim.x; 				
				clientArea.y = dpiY + trim.y;
				clientArea.width -= (clientArea.x + trim.width);
				clientArea.height -= (clientArea.y + trim.height);
				// Set default values: 
				y = clientArea.y;
				x = clientArea.x;
				gc = new GC(printer);
				int fontSize = 12;
				if (getCurrentFormat() == FormattedDisk.FILE_DISPLAY_NATIVE) {
					fontSize = 10;
				} else if (getCurrentFormat() == FormattedDisk.FILE_DISPLAY_DETAIL) {
					fontSize = 8;
				}
				normalFont = new Font(printer, new String(), fontSize, SWT.NORMAL);
				headerFont = new Font(printer, new String(), fontSize, SWT.BOLD);
				for (int i=0; i<getDisks().length; i++) {
					FormattedDisk disk = getDisk(i);
					filename = disk.getFilename();
					fileHeaders =  disk.getFileColumnHeaders(getCurrentFormat());
					gc.setFont(headerFont);
					computeHeaderWidths();
					printFileHeaders();
					gc.setFont(normalFont);
					println(disk.getDiskName());
					try {
						printFiles(disk, 1);
		            } catch (DiskException e) {
		            	DiskExplorerTab.this.diskWindow.handle(e);
		            }
				}
				if (y != clientArea.y) {	// partial page
					printFooter();
					printer.endPage();
				}
				printer.endJob();
			}
		}
		protected void computeHeaderWidths() {
			int totalWidth = 0;
			int[] widths = new int[fileHeaders.size()];
			for (int i=0; i<fileHeaders.size(); i++) {
				FileColumnHeader header = (FileColumnHeader) fileHeaders.get(i);
				widths[i] = (header.getMaximumWidth() >= header.getTitle().length()) ?
					header.getMaximumWidth() : header.getTitle().length();
				totalWidth+= widths[i];
			}
			printColumnWidths = new int[fileHeaders.size()];
			printColumnPosition = new int[fileHeaders.size()];
			int position = clientArea.x;
			for (int i=0; i<fileHeaders.size(); i++) {
				printColumnWidths[i] = (widths[i] * clientArea.width) / totalWidth;
				printColumnPosition[i] = position; 
				position+= printColumnWidths[i];
			}
		}
		protected void printFileHeaders() {
			for (int i=0; i<fileHeaders.size(); i++) {
				FileColumnHeader header = (FileColumnHeader) fileHeaders.get(i);
				print(i, header.getTitle(), header.getAlignment());
			}
			println(new String());
		}
		protected void print(int column, String text, int alignment) {
			int x0 = printColumnPosition[column];
			int x1 = (column+1 < printColumnPosition.length) ?
					printColumnPosition[column+1] : clientArea.width;
			int w = printColumnWidths[column];
			switch (alignment) {
				case FileColumnHeader.ALIGN_LEFT:
					x = x0;
					break;
				case FileColumnHeader.ALIGN_CENTER:
					x = x0 + (w - gc.stringExtent(text).x)/2;
					break;
				case FileColumnHeader.ALIGN_RIGHT:
					x = x1 - gc.stringExtent(text).x;
					break;
			}
			gc.drawString(text,x,y);
		}
		protected void println(String string) {
			if (y == clientArea.y) {	// start of page
				printer.startPage();
				printHeader();
				y++;	// hack
				printFileHeaders();
			}
			gc.drawString(string, x, y);
			x = clientArea.x;
			y+= gc.stringExtent(string).y;
			if (y > (clientArea.y + clientArea.height)) {	// filled a page
				printFooter();
				printer.endPage();
				y = clientArea.y;
			}
		}
		protected void printHeader() {
			Point point = gc.stringExtent(filename);
			gc.drawString(filename, 
				clientArea.x + (clientArea.width - point.x)/2, 
				y - dpiY + point.y);
		}
		protected void printFooter() {
			TextBundle textBundle = UiBundle.getInstance();
			String text = textBundle.format("PageNumberText", page); //$NON-NLS-1$
			Point point = gc.stringExtent(text);
			gc.drawString(text, 
				clientArea.x + (clientArea.width - point.x)/2, 
				clientArea.y + clientArea.height + dpiY - point.y);
			page++;
		}
		protected void printFiles(DirectoryEntry directory, int level) throws DiskException {
		    for (FileEntry fileEntry : directory.getFiles()) {
				if (!fileEntry.isDeleted() || isShowDeletedFiles()) {
					List<String> columns = fileEntry.getFileColumnData(getCurrentFormat());
					for (int i=0; i<columns.size(); i++) {
						FileColumnHeader header = (FileColumnHeader) fileHeaders.get(i);
						String text = (String)columns.get(i);
						if ("name".equalsIgnoreCase(header.getTitle())) { //$NON-NLS-1$
							for (int l=0; l<level; l++) {
								text = "  " + text; //$NON-NLS-1$
							}
						}
						print(i, text, header.getAlignment());
					}
					println(new String());
					if (fileEntry.isDirectory()) {
						printFiles((DirectoryEntry)fileEntry, level+1);
					}
				}
			}
		}
	}
	/**
	 * Print the file listing for this disk. 
	 */
	protected void print() {
		PrintDialog printDialog = new PrintDialog(shell);
		PrinterData printerData = printDialog.open();
		if (printerData == null) {
			// cancelled
			return;
		}
		final Printer printer = new Printer(printerData);
		new Thread() {
			public void run() {
				new Printing(printer).run();
				printer.dispose();
			}
		}.start();
	}
	
	/**
	 * Change the disk to a new image order.  It is assumed that the order is
	 * appropriate - that should be handled by the menuing.
	 */
	protected void changeImageOrder(String extension, TrackSectorDevice targetDevice) {
		try {
            FormattedDisk disk = disks[0];
            TrackSectorDevice sourceDevice = TrackSectorDeviceAdapter.from(disk);
            AppleUtil.changeOrderBySector(sourceDevice, targetDevice);
			String filename = disks[0].getFilename();
			if (filename.toLowerCase().endsWith(".gz")) {
				int chop = filename.lastIndexOf(".", filename.length()-4);
				filename = filename.substring(0, chop+1) + extension + ".gz";
			} else {
				int chop = filename.lastIndexOf(".");
				filename = filename.substring(0, chop+1) + extension;
			}
            // Since this is so specialized, doing this swap as a one-off...
            disks[0] = switch(disks[0]) {
                case CpmFormatDisk ignored -> {
                    BlockDevice blockDevice = new TrackSectorToBlockAdapter(targetDevice, TrackSectorToBlockAdapter.BlockStyle.CPM);
                    yield new CpmFormatDisk(filename, blockDevice);
                }
                case DosFormatDisk ignored -> new DosFormatDisk(filename, targetDevice, DosFormatDisk.CATALOG_TRACK);
                case GutenbergFormatDisk ignored -> new GutenbergFormatDisk(filename, targetDevice);
                case NakedosFormatDisk ignored -> new NakedosFormatDisk(filename, targetDevice);
                case PascalFormatDisk ignored -> {
                    BlockDevice blockDevice = new TrackSectorToBlockAdapter(targetDevice, TrackSectorToBlockAdapter.BlockStyle.PASCAL);
                    yield new PascalFormatDisk(filename, blockDevice);
                }
                case ProdosFormatDisk ignored -> {
                    BlockDevice blockDevice = new TrackSectorToBlockAdapter(targetDevice, TrackSectorToBlockAdapter.BlockStyle.PRODOS);
                    yield new ProdosFormatDisk(filename, blockDevice);
                }
                case RdosFormatDisk ignored -> {
                    BlockDevice blockDevice = new TrackSectorToBlockAdapter(targetDevice, TrackSectorToBlockAdapter.BlockStyle.RDOS);
                    yield new RdosFormatDisk(filename, blockDevice);
                }
                default -> throw new IllegalStateException("Unexpected value: " + disks[0]);
            };
            this.formatChanged = true;
			diskWindow.setStandardWindowTitle();
		} catch (Throwable t) {
			Shell finalShell = shell;
			String errorMessage = t.getMessage();
			if (errorMessage == null) {
				errorMessage = t.getClass().getName();
			}
			MessageBox box = new MessageBox(finalShell, 
				SWT.ICON_ERROR | SWT.OK);
			box.setText(textBundle.get("ChangeImageOrderErrorTitle")); //$NON-NLS-1$
			box.setMessage(textBundle.format(
				"ChangeImageOrderErrorMessage", errorMessage)); //$NON-NLS-1$
			box.open();
		}
	}

	protected void checkDisk() throws Exception {
		// If we have more than one disk, we want to operate across all the disks!
		List<DiskCheck> diskChecks = new ArrayList<>();
		for (FormattedDisk disk : disks) {
			disk.get(DiskCheck.class).ifPresent(diskChecks::add);
		}
		if (diskChecks.isEmpty()) {
			// Shouldn't have gotten here anyway!
			return;
		}

		List<DiskCheck.Finding> results = new ArrayList<>();
		for (DiskCheck diskCheck : diskChecks) {
			results.addAll(diskCheck.scan());
		}
		if (results.isEmpty()) {
			SwtUtil.showOkDialog(shell, "Disk Check", "No errors were found in the disk check!");
			return;
		}

		int styles = SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL | SWT.RESIZE;
		if (Host.isMacosx()) {
			styles |= SWT.SHEET;
		}
		Shell dialog = new Shell(shell, styles);
		dialog.setText("Check Disk");
		dialog.setMinimumSize(640,400);
		GridLayout layout = new GridLayout();
		layout.verticalSpacing = 10;
		layout.horizontalSpacing = 10;
		layout.marginBottom = 5;
		layout.marginLeft = 5;
		layout.marginRight = 5;
		layout.marginTop = 5;
		dialog.setLayout(layout);

		// Information...
		Composite panel = new Composite(dialog, SWT.BORDER);
		final Color color = new Color(205,150,0);
		final Image warningIcon = shell.getDisplay().getSystemImage(SWT.ICON_WARNING);
		BorderLayout panelLayout = new BorderLayout();
		panelLayout.marginHeight = 5;
		panelLayout.marginWidth = 5;
		panelLayout.spacing = 10;
		panel.setLayout(panelLayout);
		panel.setBackground(color);
		panel.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		Label label = new Label(panel, SWT.NONE);
		label.setImage(warningIcon);
		label.setLayoutData(new BorderData(SWT.LEFT));
		label = new Label(panel, SWT.WRAP);
		label.setText("Please consider this capability BETA!\n\nPlease use caution!");
		label.setForeground(shell.getDisplay().getSystemColor(SWT.COLOR_BLACK));
		label.setLayoutData(new BorderData(SWT.CENTER));

		CTabFolder tabFolder = new CTabFolder(dialog, SWT.BORDER);
		tabFolder.setLayoutData(new GridData(GridData.FILL_BOTH));
		tabFolder.setLayout(new FillLayout());

		// Actionable tab
		CTabItem actionable = new CTabItem(tabFolder, SWT.NONE);
		actionable.setText("Actionable");
		Table actionTable = new Table(tabFolder, SWT.FULL_SELECTION | SWT.BORDER);
		actionable.setControl(actionTable);
		actionTable.setHeaderVisible(true);
		new TableColumn(actionTable, SWT.LEFT).setText("Classification");
		new TableColumn(actionTable, SWT.LEFT).setText("Coordinate");
		new TableColumn(actionTable, SWT.LEFT).setText("Description");
		int fixable = 0;
		for (DiskCheck.Finding finding : results) {
			if (finding.action().isPresent()) {
				fixable++;
				TableItem item = new TableItem(actionTable, SWT.NONE);
				item.setText(0, finding.classification());
				item.setText(1, finding.coordinate().toString());
				item.setText(2, finding.description());
				item.setData(finding);
			}
		}
		actionTable.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetDefaultSelected(SelectionEvent e) {
				TableItem item = actionTable.getSelection()[0];
				showFinding((DiskCheck.Finding)item.getData());
			}
		});

		// Informational tab
		CTabItem informational = new CTabItem(tabFolder, SWT.NONE);
		informational.setText("Informational");
		Table infoTable = new Table(tabFolder, SWT.FULL_SELECTION | SWT.BORDER);
		informational.setControl(infoTable);
		infoTable.setHeaderVisible(true);
		new TableColumn(infoTable, SWT.LEFT).setText("Classification");
		new TableColumn(infoTable, SWT.LEFT).setText("Coordinate");
		new TableColumn(infoTable, SWT.LEFT).setText("Description");
		for (DiskCheck.Finding finding : results) {
			if (finding.action().isEmpty()) {
				TableItem item = new TableItem(infoTable, SWT.NONE);
				item.setText(0, finding.classification());
				item.setText(1, finding.coordinate().toString());
				item.setText(2, finding.description());
				item.setData(finding);
			}
		}
		infoTable.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetDefaultSelected(SelectionEvent e) {
				TableItem item = infoTable.getSelection()[0];
				showFinding((DiskCheck.Finding)item.getData());
			}
		});

		// If we have nothing to fix, show the informational tab instead
		if (fixable == 0) {
			tabFolder.setSelection(informational);
		}

		// Adjust column size -- and make certain none are more than 2x the average (trying to prevent super wide screens)
		// Note: Same logic applied to both tabs
		Consumer<Table> adjustColumns = table -> {
			int columnWidthTotal = 0;
			for (TableColumn column : table.getColumns()) {
				column.pack();
				columnWidthTotal += column.getWidth();
			}
			int columnWidthAvg = columnWidthTotal / table.getColumns().length;
			for (TableColumn column : table.getColumns()) {
				if (column.getWidth() > columnWidthAvg * 2) {
					column.setWidth(columnWidthAvg * 2);
				}
			}
		};
		adjustColumns.accept(actionTable);
		adjustColumns.accept(infoTable);

		// Common processing
		Consumer<TableItem[]> performActions = items -> {
			int total = 0;
			int successes = 0;
			int failures = 0;
			for (TableItem item : items) {
				DiskCheck.Finding finding = (DiskCheck.Finding)item.getData();
				total++;
				if (finding.action().isPresent()) {
					try {
						finding.action().get().run();
						successes++;
					} catch (Throwable ex) {
						failures++;
					}
				}
			}
			saveToolItem.setEnabled(successes > 0);

			SwtUtil.showOkDialog(shell, "Actions completed!",
				"There were %d items. %d succeeded; %d failed.", total, successes, failures);
		};

		// Button row
		Composite buttonsRow = new Composite(dialog, SWT.NONE);
		buttonsRow.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, false, false));
		GridLayout buttonsLayout = new GridLayout(3, true);
		buttonsLayout.horizontalSpacing = 10;
		buttonsLayout.verticalSpacing = 10;
		buttonsLayout.marginTop = 5;
		buttonsLayout.marginBottom = 5;
		buttonsLayout.marginLeft = 5;
		buttonsLayout.marginRight = 5;
		buttonsRow.setLayout(buttonsLayout);
		Button closeButton = new Button(buttonsRow, SWT.PUSH);
		closeButton.setText("Close");
		closeButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		closeButton.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent e) {
				dialog.close();
				dialog.dispose();
				color.dispose();
			}
		});
		dialog.setDefaultButton(closeButton);
		Button fixSelectedButton = new Button(buttonsRow, SWT.PUSH);
		fixSelectedButton.setText("Fix Selected");
		fixSelectedButton.setEnabled(false);
		fixSelectedButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		fixSelectedButton.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent e) {
				performActions.accept(actionTable.getSelection());
				dialog.close();
				dialog.dispose();
				color.dispose();
			}
		});
		actionTable.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent e) {
				fixSelectedButton.setEnabled(actionTable.getSelectionCount() > 0);
			}
		});
		Button fixAllButton = new Button(buttonsRow, SWT.PUSH);
		fixAllButton.setText("Fix All");
		fixAllButton.setEnabled(fixable > 0);
		fixAllButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		fixAllButton.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent e) {
				performActions.accept(actionTable.getItems());
				dialog.close();
				dialog.dispose();
				color.dispose();
			}
		});

		dialog.pack();
		SwtUtil.center(shell, dialog);
		dialog.open();
	}
	protected void showFinding(DiskCheck.Finding finding) {
		int styles = SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL | SWT.RESIZE;
		if (Host.isMacosx()) {
			styles |= SWT.SHEET;
		}
		Shell dialog = new Shell(shell, styles);
		dialog.setText("Finding Detail");
		dialog.setMinimumSize(320, 200);
		dialog.setLayout(new FillLayout());
		Composite composite = new Composite(dialog, SWT.NONE);
		composite.setLayout(new GridLayout(2, false));
		// Shared label creation logic:
        BiConsumer<String,String> makeLabel = (key,value) -> {
			Label label = new Label(composite, SWT.BOLD);
			label.setText(key);
			label.setLayoutData(new GridData(GridData.HORIZONTAL_ALIGN_BEGINNING | GridData.VERTICAL_ALIGN_BEGINNING));
			label = new Label(composite, SWT.WRAP);
			label.setText(value);
			label.setLayoutData(new GridData(GridData.HORIZONTAL_ALIGN_BEGINNING | GridData.GRAB_HORIZONTAL));
		};
		makeLabel.accept("Classification:", finding.classification());
		makeLabel.accept("Coordinate:", finding.coordinate().toString());
		makeLabel.accept("Description:", finding.description());
		makeLabel.accept("Actionable?", finding.action().isPresent() ? "Yes" : "No");

		Button close = new Button(composite, SWT.PUSH);
		close.setText("Close");
		dialog.setDefaultButton(close);
		close.setLayoutData(new GridData(SWT.CENTER, SWT.BOTTOM, true, true, 2, 1));
		close.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent e) {
				dialog.close();
				dialog.dispose();
			}
		});

		dialog.pack();
		SwtUtil.center(shell, dialog);
		dialog.open();
	}

	protected void optimizeDisk() {
		int completed = 0;
		int didntNeed = 0;
		int skipped = 0;
		for (FormattedDisk disk : disks) {
			Optional<DiskOptimizer> opt = disk.get(DiskOptimizer.class);
			if (opt.isEmpty()) {
				skipped++;
				continue;
			}
			DiskOptimizer optimizer = opt.get();
			if (!optimizer.canOptimizeDisk()) {
				didntNeed++;
				continue;
			}
			optimizer.optimizeDisk();
			completed++;
		}

		MessageBox box = new MessageBox(shell, SWT.ICON_INFORMATION | SWT.CLOSE);
		box.setText("Optimization results");
		box.setMessage(String.format("%d disks were optimized, %d disks didn't need optimization, and %d disks were skipped.",
				completed, didntNeed, skipped));
		box.open();
	}

	/**
	 * Construct the popup menu for the export button on the toolbar.
	 */
	protected Menu createChangeImageOrderMenu() {
		Menu menu = new Menu(shell, SWT.NONE);
		menu.addMenuListener(new MenuAdapter() {
			public void menuShown(MenuEvent event) {
                Device device = DeviceAdapter.from(getDisk(0));
				Menu theMenu = (Menu) event.getSource();
				MenuItem[] subItems = theMenu.getItems();
				// Nibble Order (*.nib)
				subItems[0].setSelection(device.is(Hint.NIBBLE_SECTOR_ORDER));
				// DOS Order (*.dsk)
				subItems[1].setSelection(device.is(Hint.DOS_SECTOR_ORDER));
				// ProDOS Order (*.po)
				subItems[2].setSelection(device.is(Hint.PRODOS_BLOCK_ORDER));
			}
		});
			
		MenuItem item = new MenuItem(menu, SWT.RADIO);
		item.setText(textBundle.get("ChangeToNibbleOrderMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
                Device device = DeviceAdapter.from(getDisk(0));
				if (!device.is(Hint.NIBBLE_SECTOR_ORDER)) {
                    Source nibbleSource = DataBufferSource.create(DiskConstants.APPLE_140KB_NIBBLE_DISK, "new-image.nib").get();
                    TrackSectorDevice nibbleDevice = TrackSectorNibbleDevice.create(new NibbleImage(nibbleSource), 16);
					nibbleDevice.format();
					changeImageOrder("nib",
                            SkewedTrackSectorDevice.physicalToDosSkew(nibbleDevice));
				}
			}
		});

		item = new MenuItem(menu, SWT.RADIO);
		item.setText(textBundle.get("ChangeToDosOrderMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
                Device device = DeviceAdapter.from(getDisk(0));
				if (!device.is(Hint.DOS_SECTOR_ORDER)) {
                    Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new-image.do").get();
					changeImageOrder("dsk",
                            new OrderedTrackSectorDevice(source, SectorOrder.DOS));
				}
			}
		});

		item = new MenuItem(menu, SWT.RADIO);
		item.setText(textBundle.get("ChangeToProdosOrderMenuItem")); //$NON-NLS-1$
		item.addSelectionListener(new SelectionAdapter() {
			public void widgetSelected(SelectionEvent event) {
                Device device = DeviceAdapter.from(getDisk(0));
				if (!device.is(Hint.PRODOS_BLOCK_ORDER)) {
                    Source source = DataBufferSource.create(DiskConstants.APPLE_140KB_DISK, "new-image.po").get();
					changeImageOrder("po",
                            SkewedTrackSectorDevice.dosToPascalSkew(new OrderedTrackSectorDevice(source, SectorOrder.DOS)));
				}
			}
		});
		
		return menu;
	}
	
	protected void setFileFilter(FileFilter fileFilter) {
		this.fileFilter = fileFilter;
	}
	
	protected void setShowDeletedFiles(boolean showDeletedFiles) {
		this.showDeletedFiles = showDeletedFiles;
	}
	
	protected boolean isShowDeletedFiles() {
		return showDeletedFiles;
	}
	
	protected Menu getChangeImageOrderMenu() {
		if (changeImageOrderMenu == null) {
			changeImageOrderMenu = createChangeImageOrderMenu();
		}
		return changeImageOrderMenu;
	}
	
	protected ToolBar getToolBar() {
		return toolBar;
	}
	
	protected FormattedDisk[] getDisks() {
		return disks;
	}
	
	protected FormattedDisk getDisk(int diskNumber) {
		return disks[diskNumber];
	}
	
	protected int getCurrentFormat() {
		return currentFormat;
	}
	
	protected Tree getDirectoryTree() {
		return directoryTree;
	}
	
	protected AppleWorksWordProcessorFileFilter getAwpFilter() {
		return awpFilter;
	}
	
	protected GutenbergFileFilter getGutenbergFilter() {
		return gutenbergFilter;
	}
	
	protected GraphicsFileFilter getGraphicsFilter() {
		return graphicsFilter;
	}
	
	protected ToolItem getImportToolItem() {
		return importToolItem;
	}
	
	protected ToolItem getExportToolItem() {
		return exportToolItem;
	}

	protected Table getFileTable() {
		return fileTable;
	}
	
	protected ToolItem getDeleteToolItem() {
		return deleteToolItem;
	}
	
	protected ToolItem getViewFileToolItem() {
		return viewFileItem;
	}
	
	protected List<FileEntry> getCurrentFileList() {
		return currentFileList;
	}
	
	protected ToolItem getSaveToolItem() {
		return saveToolItem;
	}
	
	protected ToolItem getShowDeletedFilesToolItem() {
		return showDeletedFilesToolItem;
	}	
}
