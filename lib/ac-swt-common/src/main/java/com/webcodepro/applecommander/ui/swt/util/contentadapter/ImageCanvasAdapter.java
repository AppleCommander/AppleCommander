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
package com.webcodepro.applecommander.ui.swt.util.contentadapter;

import com.webcodepro.applecommander.ui.swt.util.ImageCanvas;
import com.webcodepro.applecommander.ui.swt.util.SwtUtil;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.printing.Printer;

/**
 * Content-specific adapter for an ImageCanvas.
 * 
 * @author Rob Greene
 */
public class ImageCanvasAdapter implements ContentTypeAdapter {
	private final ImageCanvas imageCanvas;
	private final String printJobName;
	
	public ImageCanvasAdapter(ImageCanvas imageCanvas, String printJobName) {
		this.imageCanvas = imageCanvas;
		this.printJobName = printJobName;
	}
	
	public void print() {
		final Printer printer = SwtUtil.showPrintDialog(imageCanvas);
		if (printer == null) return;	// Print was cancelled
		new Thread(new Runnable() {
			public void run() {
				GC gc = null;
				try {
					printer.startJob(getPrintJobName());
					printer.startPage();
					Point dpi = printer.getDPI();
					Image image = getImageCanvas().getImage();
					int imageWidth = image.getImageData().width;
					int imageHeight = image.getImageData().height;
					int printedWidth = scaleToPrinter(imageWidth, dpi.x);
					int printedHeight = scaleToPrinter(imageHeight, dpi.y);
					gc = new GC(printer);
					gc.drawImage(image,
						0, 0, imageWidth, imageHeight,
						0, 0, printedWidth, printedHeight);
					printer.endPage();
					printer.endJob();
				} finally {
					if (gc != null) gc.dispose();
					printer.dispose();
				}
			}
		}).start();
	}

	/**
	 * Scale a length in screen pixels (96 per inch) to printer dots at the
	 * given printer resolution, keeping the fraction: integer division
	 * printed a 300 dpi page at 3x instead of 3.125x, and a printer under
	 * 96 dpi at zero size.
	 */
	public static int scaleToPrinter(int pixels, int printerDpi) {
		return (int) Math.round(pixels * (printerDpi / 96.0));
	}
	
	public void selectAll() {
		// N/A?
	}
	
	public void copy() {
		// TODO: Can SWT copy an image to the clipboard?
		//	Clipboard clipboard = new Clipboard(shell.getDisplay());
		//	String[] typeNames = clipboard.getAvailableTypeNames();
		// look at the typeNames - nothing that looks like an image?!
		//	clipboard.dispose();
	}
	
	protected ImageCanvas getImageCanvas() {
		return imageCanvas;
	}
	
	protected String getPrintJobName() {
		return printJobName;
	}
}