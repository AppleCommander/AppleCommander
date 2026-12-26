/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2003-2022 by Robert Greene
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
package com.webcodepro.applecommander.util;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * ":", "," and ";" inside a quoted string are part of the string, not
 * separators of their own.
 */
public class BasicTokenizerQuotedStringTest {
    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    public void applesoftKeepsSeparatorsInsideQuotes() {
        // 10 PRINT "A:B,C;D";X
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        line.writeBytes(new byte[] { 0x0a, 0x00, (byte) 0xba });   // line 10, PRINT
        line.writeBytes(ascii("\"A:B,C;D\";X"));
        line.write(0);
        byte[] body = line.toByteArray();
        ByteArrayOutputStream program = new ByteArrayOutputStream();
        int next = 0x0801 + 2 + body.length;
        program.writeBytes(new byte[] { (byte) next, (byte) (next >> 8) });
        program.writeBytes(body);
        program.writeBytes(new byte[] { 0, 0 });

        ApplesoftTokenizer tokenizer = new ApplesoftTokenizer(program.toByteArray());
        List<String> pieces = new ArrayList<>();
        ApplesoftToken token;
        while ((token = tokenizer.getNextToken()) != null) {
            if (token.isLineNumber()) pieces.add("#" + token.getLineNumber());
            else if (token.isToken()) pieces.add(token.getTokenString().trim());
            else pieces.add(token.getStringValue());
        }
        assertEquals(List.of("#10", "PRINT", "\"A:B,C;D\"", ";", "X"), pieces);
    }

    @Test
    public void applesoftUnclosedQuoteRunsToEndOfLine() {
        // 20 PRINT "A:B   (no closing quote; Applesoft allows that)
        byte[] program = { 0x0b, 0x08, 0x14, 0x00, (byte) 0xba, '"', 'A', ':', 'B', 0, 0, 0 };
        ApplesoftTokenizer tokenizer = new ApplesoftTokenizer(program);
        tokenizer.getNextToken();   // line number
        tokenizer.getNextToken();   // PRINT
        assertEquals("\"A:B", tokenizer.getNextToken().getStringValue());
    }

    @Test
    public void applesoftSeparatorsOutsideQuotesStillSplit() {
        // 30 A=1:B=2
        byte[] program = { 0x0c, 0x08, 0x1e, 0x00, 'A', (byte) 0xd0, '1', ':', 'B', (byte) 0xd0, '2', 0, 0, 0 };
        ApplesoftTokenizer tokenizer = new ApplesoftTokenizer(program);
        tokenizer.getNextToken();
        assertEquals("A", tokenizer.getNextToken().getStringValue());
        tokenizer.getNextToken();   // =
        assertEquals("1", tokenizer.getNextToken().getStringValue());
        assertEquals(":", tokenizer.getNextToken().getStringValue());
    }

    @Test
    public void businessBasicKeepsSeparatorsInsideQuotes() {
        // Two-byte file length, then a line: length byte, line number, text, 0; then 0.
        byte[] text = ascii("\"X:Y,Z\"");
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.writeBytes(new byte[] { 0, 0 });
        file.write(3 + text.length + 1);
        file.writeBytes(new byte[] { 0x28, 0x00 });   // line 40
        file.writeBytes(text);
        file.write(0);
        file.write(0);

        BusinessBASICTokenizer tokenizer = new BusinessBASICTokenizer(file.toByteArray());
        assertEquals(40, tokenizer.getNextToken().getLineNumber());
        assertEquals("\"X:Y,Z\"", tokenizer.getNextToken().getStringValue());
    }
}
