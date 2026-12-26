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
package com.webcodepro.applecommander.ui.swt.filteradapter;

import com.webcodepro.applecommander.storage.filters.ApplesoftFileFilter;
import com.webcodepro.applecommander.ui.swt.FileViewerWindow;
import com.webcodepro.applecommander.ui.swt.util.contentadapter.StyledTextAdapter;
import com.webcodepro.applecommander.util.ApplesoftToken;
import com.webcodepro.applecommander.util.ApplesoftTokenizer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Display;

/**
 * Provides a view of a syntax-colored Applesoft program listing.
 * 
 * @author Rob Greene
 */
public class ApplesoftFilterAdapter extends FilterAdapter {
	private StyledText styledText;
	private Color separatorColor;
	private Color stringColor;
	private Color tokenColor;
	private int fontSize = 10;
	private Font courier;

	public ApplesoftFilterAdapter(FileViewerWindow window, String text, String toolTipText, Image image) {
		super(window, text, toolTipText, image);
	}

	public void display() {
		if (styledText == null) {
			createStyledText();
		}
		Point size = styledText.computeSize(SWT.DEFAULT, SWT.DEFAULT, true);
		getComposite().setContent(styledText);
		getComposite().setExpandHorizontal(true);
		getComposite().setExpandVertical(true);
		getComposite().setMinWidth(size.x);
		getComposite().setMinHeight(size.y);
		getComposite().getContent().addListener(SWT.KeyUp, getToolbarCommandHandler());
			
		setContentTypeAdapter(new StyledTextAdapter(styledText, getFileEntry().getFilename()));
		getWindow().setZoomText("Font: %s, %spt", courier.getFontData()[0].getName(), fontSize);
	}
	
	public void dispose() {
		styledText.dispose();
		separatorColor.dispose();
		tokenColor.dispose();
		stringColor.dispose();
		if (courier != null) {
			courier.dispose();
		}
	}

	protected void createStyledText() {
		courier = new Font(getComposite().getDisplay(), "Courier", fontSize, SWT.NORMAL); //$NON-NLS-1$

		if (Display.isSystemDarkTheme()) {
			separatorColor = new Color(getComposite().getDisplay(), 255, 128, 128);
			tokenColor = new Color(getComposite().getDisplay(), 192, 192, 255);
			stringColor = new Color(getComposite().getDisplay(), 128, 255, 128);
		} else {
			separatorColor = new Color(getComposite().getDisplay(), 192, 0, 0);
			tokenColor = new Color(getComposite().getDisplay(), 0, 0, 192);
			stringColor = new Color(getComposite().getDisplay(), 0, 192, 0);
		}

		styledText = new StyledText(getComposite(), SWT.NONE);
		styledText.setForeground(getComposite().getForeground());
		styledText.setFont(courier);
		styledText.setEditable(false);

		ApplesoftTokenizer tokenizer = new ApplesoftTokenizer(getFileEntry());
		boolean firstLine = true;
		while (tokenizer.hasMoreTokens()) {
			ApplesoftToken token = tokenizer.getNextToken();
			if (token == null) {
				continue;	// should be end of program...
			} else if (token.isLineNumber()) {
				if (firstLine) {
					firstLine = false;
				} else {
					styledText.append("\n"); //$NON-NLS-1$
				}
				styledText.append(Integer.toString(token.getLineNumber()));
				styledText.append(" "); //$NON-NLS-1$
			} else if (token.isCommandSeparator() || token.isExpressionSeparator()) {
				int caretOffset = styledText.getCharCount();
				styledText.append(token.getStringValue());
				StyleRange styleRange = new StyleRange();
				styleRange.start = caretOffset;
				styleRange.length = token.getStringValue().length();
				styleRange.foreground = separatorColor;
				styledText.setStyleRange(styleRange);
			} else if (token.isEndOfCommand()) {
				styledText.append("\n"); //$NON-NLS-1$
			} else if (token.isString()) {
				int caretOffset = styledText.getCharCount();
				styledText.append(token.getStringValue());
				StyleRange styleRange = new StyleRange();
				styleRange.start = caretOffset;
				styleRange.length = token.getStringValue().length();
				styleRange.foreground = stringColor;
				styledText.setStyleRange(styleRange);
			} else if (token.isToken()) {
				int caretOffset = styledText.getCharCount();
				styledText.append(token.getTokenString());
				StyleRange styleRange = new StyleRange();
				styleRange.start = caretOffset;
				styleRange.length = token.getTokenString().length();
				styleRange.foreground = tokenColor;
				styledText.setStyleRange(styleRange);
			}
		}
		// Machine code kept after the program is listed after it, as the exported listing shows it.
		String code = ApplesoftFileFilter.codeAfterProgram(getFileEntry().getFileData(),
				tokenizer.getProgramEnd(), getFileEntry().getAddress());
		if (!code.isEmpty()) {
			styledText.append("\n\n"); //$NON-NLS-1$
			styledText.append(code);
		}
	}

	@Override
	public void increaseSize() {
		fontSize++;
		updateFontSize();
	}

	@Override
	public void decreaseSize() {
		fontSize--;
		if  (fontSize < 8) {
			fontSize = 8;
		}
		updateFontSize();
	}

	public void updateFontSize() {
		Font oldFont = courier;
		courier = new Font(getComposite().getDisplay(), "Courier", fontSize, SWT.NORMAL); //$NON-NLS-1$
		styledText.setFont(courier);
		if (oldFont != null) {
			oldFont.dispose();
		}
	}
}
