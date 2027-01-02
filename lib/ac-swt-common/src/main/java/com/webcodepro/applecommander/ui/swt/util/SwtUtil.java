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
package com.webcodepro.applecommander.ui.swt.util;

import com.webcodepro.applecommander.ui.UiBundle;
import com.webcodepro.applecommander.util.TextBundle;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.ScrolledComposite;
import org.eclipse.swt.graphics.FontMetrics;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.printing.PrintDialog;
import org.eclipse.swt.printing.Printer;
import org.eclipse.swt.printing.PrinterData;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;

/**
 * SWT-related utility code.
 * <p>
 * Date Created: Mar 5, 2003
 * @author Rob Greene
 */
public class SwtUtil {
	private static final TextBundle textBundle = UiBundle.getInstance();
	
	/**
	 * Center the child shell within the parent shell window.
	 */
	public static void center(Shell parent, Shell child) {
		int x = parent.getLocation().x + 
			(parent.getSize().x - child.getSize().x) / 2;
		int y = parent.getLocation().y +
			(parent.getSize().y - child.getSize().y) / 2;
		if (x < 0) x = 0;
		if (y < 0) y = 0;
		child.setLocation(x,y);
	}

	/**
	 * Setup some sensible paging information.
	 */
	@SuppressWarnings("deprecation")   // Using deprecated method for older RPi SWT version
    public static void setupPagingInformation(ScrolledComposite composite) {
		GC gc = new GC(composite);
		FontMetrics fontMetrics = gc.getFontMetrics();
		gc.dispose();
		int fontHeight = fontMetrics.getHeight();
		int fontWidth = fontMetrics.getAverageCharWidth();
		Rectangle clientArea = composite.getClientArea();
		int lines = clientArea.height / fontHeight;
		int pageHeight = lines * fontHeight;
		int pageWidth = clientArea.width - fontWidth; 
		composite.getVerticalBar().setIncrement(fontHeight);
		composite.getVerticalBar().setPageIncrement(pageHeight);
		composite.getHorizontalBar().setIncrement(fontWidth);
		composite.getHorizontalBar().setPageIncrement(pageWidth);
	}
	
	/**
	 * Display the Print dialog helper method. 
	 */
	public static Printer showPrintDialog(Control control) {
		PrintDialog dialog = new PrintDialog(control.getShell());
		PrinterData printerData = dialog.open();
		if (printerData == null) return null;
		return new Printer(printerData);
	}
	
	/**
	 * Display a dialog box with the question icon and a yes/no button selection.
	 */
	public static int showYesNoDialog(Shell shell, String title, String message) {
		MessageBox messageBox = new MessageBox(shell, SWT.ICON_QUESTION | SWT.YES | SWT.NO);
		messageBox.setText(title);
		messageBox.setMessage(message);
		return messageBox.open();
	}
	
	/**
	 * Display a dialog box with the error icon and a ok/cancel button selection.
	 */
	public static int showOkCancelErrorDialog(Shell shell, String title, String message) {
		MessageBox messageBox = new MessageBox(shell, SWT.ICON_ERROR | SWT.OK | SWT.CANCEL);
		messageBox.setText(title);
		messageBox.setMessage(message);
		return messageBox.open();
	}

	/**
	 * Display a dialog box with the error icon and only the ok button.
	 */
	public static void showErrorDialog(Shell shell, String title, String message) {
		MessageBox messageBox = new MessageBox(shell, SWT.ICON_ERROR | SWT.OK);
		messageBox.setText(title);
		messageBox.setMessage(message);
		messageBox.open();
	}

	/**
	 * Display a system-level error dialog box.
	 */
	public static void showSystemErrorDialog(Shell shell, Throwable throwable) {
		showErrorDialog(shell, textBundle.get("SystemErrorTitle"), //$NON-NLS-1$
			textBundle.format("SystemErrorMessage", throwable.getMessage())); //$NON-NLS-1$
	}

	/**
	 * Ask for a name in a small modal dialog. Returns what was typed, or null when canceled.
	 */
	public static String askForName(Shell parent, String title, String prompt, String initial) {
		Shell dialog = new Shell(parent, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
		dialog.setText(title);
		dialog.setLayout(new GridLayout(2, false));
		Label label = new Label(dialog, SWT.NONE);
		label.setText(prompt);
		label.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
		Text text = new Text(dialog, SWT.BORDER | SWT.SINGLE);
		text.setText(initial == null ? "" : initial); //$NON-NLS-1$
		text.selectAll();
		GridData textData = new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1);
		textData.widthHint = 260;
		text.setLayoutData(textData);
		String[] result = { null };
		Button ok = new Button(dialog, SWT.PUSH);
		ok.setText(textBundle.get("OkButton")); //$NON-NLS-1$
		ok.setLayoutData(new GridData(SWT.END, SWT.CENTER, true, false));
		ok.addListener(SWT.Selection, _ -> { result[0] = text.getText(); dialog.close(); });
		Button cancel = new Button(dialog, SWT.PUSH);
		cancel.setText(textBundle.get("CancelButton")); //$NON-NLS-1$
		cancel.addListener(SWT.Selection, _ -> dialog.close());
		dialog.setDefaultButton(ok);
		dialog.pack();
		center(parent, dialog);
		dialog.open();
		Display display = parent.getDisplay();
		while (!dialog.isDisposed()) {
			if (!display.readAndDispatch()) display.sleep();
		}
		return result[0];
	}

	/**
	 * Display an informational dialog box with OK.
	 */
	public static void showOkDialog(Shell shell, String title, String fmt, Object... args) {
		MessageBox messageBox = new MessageBox(shell, SWT.ICON_QUESTION | SWT.OK);
		messageBox.setText(title);
		messageBox.setMessage(String.format(fmt, args));
		messageBox.open();
	}
}
