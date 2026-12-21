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
package org.applecommander.converter;

import org.applecommander.filestore.FileEntry;
import org.applecommander.util.DataBuffer;

/// Filter the given file as an Integer BASIC file.
///
/// On disk, it looks similar to Applesoft - first two bytes are length; rest of
/// image is raw data for Integer Basic.
///
/// | Size | Description |
/// | :--: | :--- |
/// | 1 | length of line |
/// | 2 | line number |
/// | * | line data |
/// | `$01` | end of line |
///
/// Repeat until end of program (line length of 0).
///
/// Tokens are `$00` - `$7F`, some are duplicated.
///
/// `$01` is end of line.
///
/// `$B0` - `$B9` = signifies a number stored in a word.
///
/// Notes: The `$01` as EOL marker isn't a hard rule. `COLOR DEMO` on the DOS 3.2 System Master disk
/// has a line 800 that ends with `$1A`. And Integer BASIC has no issues with it. `$1A` is the `<=` token.
/// Something similar happens with `APPLE-TREK`.
///
/// ```
/// $0004C0                                          31 20 03                1 .
///                                      49 bytes ---^^ ^^^^^-- line 800
/// $0004D0  4D C3 03 C1 40 70 28 D5  D3 C5 A0 D4 C8 C5 A0 C7  MC.A@p(U SE THE G
///        CALL C  :  A  $  =  "  U   S  E  _  T  H  E  _  G
/// $0004E0  C1 CD C5 A0 C3 CF CE D4  D2 CF CC D3 A0 C1 CE C4  AME CONT ROLS AND
///          A  M  E  _  C  O  N  T   R  O  L  S  _  A  N  D
/// $0004F0  A0 C2 D5 D4 D4 CF CE D3  AE 29 03 5C D4 1A         BUTTONS .).\T.
///          _  B  U  T  T  O  N  S   .  "  :  GOSUB T "<=" <-- never shows in listing.
/// ```
public class IntegerBASICConverter implements BASICConverter {
    public static final int EOL_MARKER = 0x01;
    public static final int COLON = 0x03;
    public static final int TOKEN_GOSUB = 0x5c;
    public static final int TOKEN_REM = 0x5d;
    public static final int TOKEN_GOTO = 0x5f;
    public static final int STRING_START = 0x28;
    public static final int STRING_END = 0x29;
    public static final String[] TOKENS = {
            null,	 	null, 		null,	":",		"LOAD",	"SAVE",	null, 		"RUN",	// $00-$07
            null,		"DEL",		",",	"NEW",		"CLR",		"AUTO",	null,		"MAN",	// $08-$0F
           "HIMEM:",	"LOMEM:",	"+",	"-",		"*",		"/",		"=",		"#",	// $10-$17
           ">=",		">",		"<=",	"<>",		"<",		"AND",	"OR",		"MOD",// $18-$1F
           "^",		null,		"(",	",",		"THEN",	"THEN",	",",		",",	// $20-$27
           "\"",		"\"",		"(",	null,		null,		"(",		"PEEK",	"RND",// $28-$2F
           "SGN",		"ABS",		"PDL",	null,		"(",		"+",		"-",		"NOT",	// $30-$37
           "(",		"=",		"#",	"LEN(",	"ASC(",	"SCRN(",	",",		"(",	// $38-$3F
           "$",		null,		"(",	",",		",",		";",		";",		";",	// $40-$47
           ",",		",",		",",	"TEXT",	"GR",		"CALL",	"DIM",		"DIM",	// $48-$4F
           "TAB",		"END",		"INPUT",	"INPUT",	"INPUT",	"FOR",	"=",		"TO",	// $50-$57
           "STEP",	"NEXT",	",",	"RETURN",	"GOSUB",	"REM",		"LET",		"GOTO",// $58-$5F
           "IF",		"PRINT",	"PRINT",	"PRINT",	"POKE",	",",	"COLOR=",	"PLOT",// $60-$67
           ",",		"HLIN",	",",	"AT",		"VLIN",	",",		"AT",		"VTAB",// $68-$6F
           "=",		"=",		")",	null,		"LIST",	",",		null,		"POP",	// $70-$77
            null,		"NO DSP",	"NO TRACE",	"DSP",	"DSP",	"TRACE",	"PR #",	"IN #"	// $78-$7F
    };

    private final DataBuffer program;

    public IntegerBASICConverter(FileEntry fileEntry) {
        this(fileEntry.getDataFork());
    }
    public IntegerBASICConverter(DataBuffer program) {
        this.program = program;
    }

    @Override
    public void generate(EventHandler handler) {
        program.position(0);
        while (program.hasRemaining()) {
            int lineLength = program.readUnsignedByte();
            // Look at last byte of line. We are +1 into the line (read the length) and need to look at last byte. So -2.
            if (program.getUnsignedByte(program.position()+lineLength-2) != EOL_MARKER) {
                // Presuming this is binary content since the end of line marker is not present.
                // ... And that the chunk of binary runs to the end of the program.
                int first = program.position();
                int length = program.limit() - first;
                handler.rawBytes(program.slice(first, length).asBytes());
                return;
            }
            int lineNumber = program.readUnsignedShort();
            handler.startOfLine(String.format("%5d ", lineNumber));
            while (program.peekUnsignedByte() != EOL_MARKER) {
                int n = program.readUnsignedByte();
                // Token
                if (n < 0x80) {
                    String token = TOKENS[n];
                    switch (n) {
                        case TOKEN_REM -> {
                            String comment = scanWhile(program, -1, ch -> ch != EOL_MARKER);
                            handler.comment(token + comment);
                        }
                        case STRING_START -> {
                            String string = scanWhile(program, '"', ch -> ch != STRING_END);
                            handler.string(string + '"');
                            program.readUnsignedByte(); // consume the STRING_END
                        }
                        // Token. Note we try to classify it as a token or a syntax character.
                        default -> {
                            if (token != null) {
                                char firstChar = token.charAt(0);
                                if (Character.isLetter(firstChar)) {
                                    handler.token(" " + token + " ");
                                }
                                else {
                                    handler.syntax(token);
                                }
                            }
                            // Try to figure out if this is an expression OR a static line number.
                            if (n == TOKEN_GOSUB || n == TOKEN_GOTO) {
                                int next = program.peekUnsignedByte();
                                int last = program.getUnsignedByte(program.position()+3);
                                if ((next >= 0xb0 && next <= 0xb9) && (last == EOL_MARKER || last == COLON)) {
                                    program.readUnsignedByte();     // This is the number marker
                                    int value = program.readUnsignedShort();
                                    handler.targetLine(Integer.toString(value));
                                }
                            }
                        }
                    }
                // Number
                } else if (n >= 0xb0 && n <= 0xb9) {
                    int value = program.readUnsignedShort();
                    handler.number(Integer.toString(value));
                // Identifier
                } else {
                    String identifier = scanWhile(program, n, ch -> ch >= 0x80);
                    handler.identifier(identifier);
                }
            }
            handler.endOfLine();
            // Read that EOL_MARKER from the input stream
            program.readUnsignedByte();
        }
    }
}
