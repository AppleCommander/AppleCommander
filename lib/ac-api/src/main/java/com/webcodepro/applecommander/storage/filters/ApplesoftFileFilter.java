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
package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.util.ApplesoftToken;
import com.webcodepro.applecommander.util.ApplesoftTokenizer;

import org.applecommander.disassembler.api.mos6502.InstructionSet6502;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.util.Arrays;

/**
 * Filter the given file as an Applesoft file.
 * <p>
 * Date created: Nov 2, 2002 10:04:10 PM
 * @author Rob Greene
 */
public class ApplesoftFileFilter implements FileFilter {
	/**
	 * Constructor for ApplesoftFileFilter.
	 */
	public ApplesoftFileFilter() {
		super();
	}

	/**
	 * Process the given FileEntry and return a text image of the Applesoft file.
	 * @see com.webcodepro.applecommander.storage.FileFilter#filter(FileEntry)
	 */
	public byte[] filter(FileEntry fileEntry) {
		ByteArrayOutputStream byteArray = new ByteArrayOutputStream();
		PrintWriter printWriter = new PrintWriter(byteArray, true);
		ApplesoftTokenizer tokenizer = new ApplesoftTokenizer(fileEntry);
		boolean firstLine = true;
		while (tokenizer.hasMoreTokens()) {
			ApplesoftToken token = tokenizer.getNextToken();
			if (token == null) {
				break;
			} else if (token.isLineNumber()) {
				if (firstLine) {
					firstLine = false;
				} else {
					printWriter.println();
				}
				printWriter.print(token.getLineNumber());
				printWriter.print(" "); //$NON-NLS-1$
			} else if (token.isToken()) {
				printWriter.print(token.getTokenString());
			} else {
				printWriter.print(token.getStringValue());
			}
		}
		appendCodeAfterProgram(printWriter, fileEntry, tokenizer.getProgramEnd());
		printWriter.close();
		return byteArray.toByteArray();
	}

	/**
	 * Programs often keep machine code after the end of the program (its zero line link),
	 * loaded with it and started with CALL. Bytes there that are not all zero are listed
	 * after the program as 6502 code, under a comment line giving their count and address.
	 */
	private static void appendCodeAfterProgram(PrintWriter printWriter, FileEntry fileEntry, int programEnd) {
		String code = codeAfterProgram(fileEntry.getFileData(), programEnd, fileEntry.getAddress());
		if (!code.isEmpty()) {
			printWriter.println();
			printWriter.println();
			printWriter.print(code);
		}
	}

	/**
	 * The bytes after the end of an Applesoft program as 6502 code, under a comment line
	 * giving their count and address, as the listing shows them; empty when there are none
	 * or they are all zero. Used by the listing and by the desktop applications' BASIC views.
	 *
	 * @param data the program file's bytes
	 * @param programEnd the offset just past the program's zero line link, or -1 when unknown
	 * @param loadAddress the address the program loads at; 0 or less means $0801
	 */
	public static String codeAfterProgram(byte[] data, int programEnd, int loadAddress) {
		if (programEnd < 0 || programEnd >= data.length) {
			return "";
		}
		byte[] tail = Arrays.copyOfRange(data, programEnd, data.length);
		boolean allZero = true;
		for (byte b : tail) {
			allZero &= b == 0;
		}
		if (allZero) {
			return "";
		}
		int address = (loadAddress > 0 ? loadAddress : 0x801) + programEnd;
		return String.format("; %d bytes after the end of the program, at $%04X, shown as 6502 code:%n",
				tail.length, address)
				+ DisassemblyFileFilter.using(InstructionSet6502.for6502()).disassemble(tail, address);
	}

	/**
	 * Give suggested file name.
	 */
	public String getSuggestedFileName(FileEntry fileEntry) {
		String fileName = fileEntry.getFilename().trim();
		if (!fileName.toLowerCase().endsWith(".bas")) { //$NON-NLS-1$
			fileName = fileName + ".bas"; //$NON-NLS-1$
		}
		return fileName;
	}
}
