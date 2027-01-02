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
package com.webcodepro.applecommander.ui.swt.util;

import java.util.function.Consumer;

import org.eclipse.swt.dnd.DND;
import org.eclipse.swt.dnd.DropTarget;
import org.eclipse.swt.dnd.DropTargetAdapter;
import org.eclipse.swt.dnd.DropTargetEvent;
import org.eclipse.swt.dnd.FileTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Shell;

/**
 * Lets files dropped from the desktop open as disk images.
 * <p>
 * The handler that opens files is stored on a shell; windows opened from that
 * shell copy it, and every control that accepts drops looks it up through its
 * own shell. A control that already has a drop target keeps it.
 */
public final class FileDrop {
	/** The shell data key that holds the handler for dropped file paths. */
	public static final String HANDLER_KEY = "applecommander.openDroppedFiles"; //$NON-NLS-1$

	private FileDrop() {
		// static only
	}

	/** Remember the handler on a shell so its controls and child windows can find it. */
	public static void setHandler(Shell shell, Consumer<String[]> handler) {
		shell.setData(HANDLER_KEY, handler);
	}

	/** The handler stored on a shell, or null. */
	@SuppressWarnings("unchecked")
	public static Consumer<String[]> getHandler(Shell shell) {
		if (shell == null || shell.isDisposed()) {
			return null;
		}
		Object data = shell.getData(HANDLER_KEY);
		return data instanceof Consumer ? (Consumer<String[]>) data : null;
	}

	/**
	 * Accept file drops on a control and every control inside it. Does nothing
	 * when the control's shell has no handler.
	 */
	public static void installAll(Control control) {
		if (control == null || control.isDisposed() || getHandler(control.getShell()) == null) {
			return;
		}
		install(control);
		if (control instanceof Composite composite) {
			for (Control child : composite.getChildren()) {
				installAll(child);
			}
		}
	}

	/** Accept file drops on one control (not its children), if its shell has a handler. */
	public static void install(Control control) {
		if (control == null || control.isDisposed() || control.getData(DND.DROP_TARGET_KEY) != null) {
			return;
		}
		if (getHandler(control.getShell()) == null) {
			return;
		}
		DropTarget target = new DropTarget(control, DND.DROP_COPY | DND.DROP_DEFAULT);
		target.setTransfer(new Transfer[] { FileTransfer.getInstance() });
		target.addDropListener(new DropTargetAdapter() {
			@Override
			public void dragEnter(DropTargetEvent event) {
				updateDetail(event);
			}
			@Override
			public void dragOperationChanged(DropTargetEvent event) {
				updateDetail(event);
			}
			@Override
			public void drop(DropTargetEvent event) {
				Consumer<String[]> handler = getHandler(control.getShell());
				if (handler != null && event.data instanceof String[] paths && paths.length > 0) {
					handler.accept(paths);
				}
			}
		});
	}

	/** Show the copy cursor only for file drops; anything else is refused. */
	private static void updateDetail(DropTargetEvent event) {
		boolean files = false;
		for (var type : event.dataTypes) {
			if (FileTransfer.getInstance().isSupportedType(type)) {
				event.currentDataType = type;
				files = true;
				break;
			}
		}
		event.detail = files && (event.operations & DND.DROP_COPY) != 0 ? DND.DROP_COPY : DND.DROP_NONE;
	}
}
