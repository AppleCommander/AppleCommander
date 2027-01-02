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

import org.applecommander.util.DataBuffer;
import org.applecommander.util.HexDumpUtil;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppleWorksSpreadsheetConverterTest {
    @Test
    public void testArtSpreadsheet() {
        final byte[] data = HexDumpUtil.loadByteSampleFromText("""
                .hexdump
                00000000  00 00 00 00 07 14 0a 09  09 09 09 09 09 09 09 09  |................|
                00000010  09 09 09 09 09 09 09 09  09 09 09 09 09 09 09 09  |................|
                *
                00000080  09 09 09 43 41 01 00 01  31 00 02 06 00 01 00 00  |...CA...1.......|
                00000090  00 00 00 00 00 01 00 01  02 04 12 00 07 13 4e 49  |..............NI|
                000000a0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                000000b0  00 ff 00 00 00 00 00 00  00 00 02 06 00 01 00 00  |................|
                000000c0  00 00 00 00 00 01 00 01  02 05 12 00 07 13 4e 49  |..............NI|
                000000d0  00 00 01 06 00 01 00 50  00 00 0a 6e 00 00 06 53  |.......P...n...S|
                000000e0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 01  |................|
                000000f0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                *
                00000120  00 00 00 00 00 00 00 00  00 00 00 00 41 00 01 00  |............A...|
                00000130  82 01 01 01 01 01 01 01  01 01 01 02 01 41 10 01  |.............A..|
                00000140  52 6f 65 6e 69 63 6b 2c  20 4a 65 72 65 6d 79 11  |Roenick, Jeremy.|
                00000150  01 28 4a 45 4d 73 2c 53  70 65 6c 6c 43 6f 70 79  |.(JEMs,SpellCopy|
                00000160  29 08 01 42 69 6f 6c 6f  67 79 01 01 01 01 ff 17  |)..Biology......|
                00000170  00 03 00 03 01 49 44 08  01 53 74 75 64 65 6e 74  |.....ID..Student|
                00000180  06 01 47 72 61 64 65 ff  1d 00 05 00 04 01 52 57  |..Grade.......RW|
                00000190  31 11 01 57 69 6c 6c 69  61 6d 73 2c 20 52 65 67  |1..Williams, Reg|
                000001a0  67 69 65 02 01 42 ff 1e  00 06 00 04 01 44 4d 31  |gie..B.......DM1|
                000001b0  11 01 4d 75 74 6f 6d 62  6f 2c 20 44 69 6b 65 6d  |..Mutombo, Dikem|
                000001c0  62 65 03 01 43 2b ff 1c  00 07 00 04 01 4c 45 31  |be..C+.......LE1|
                000001d0  10 01 45 6c 6c 69 73 2c  20 4c 61 50 68 6f 6e 73  |..Ellis, LaPhons|
                000001e0  6f 02 01 43 ff ff ff                              |o..C...|
                000001e7
                """);

        SpreadsheetCaptureHandler expected = new  SpreadsheetCaptureHandler();
        expected.setRowNumber(1);
        expected.emptyCells(2);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("A", Alignment.DEFAULT);
        expected.stringCell("Roenick, Jeremy", Alignment.DEFAULT);
        expected.stringCell("(JEMs,SpellCopy)", Alignment.DEFAULT);
        expected.stringCell("Biology", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.setRowNumber(3);
        expected.stringCell("ID",  Alignment.DEFAULT);
        expected.stringCell("Student",  Alignment.DEFAULT);
        expected.stringCell("Grade",  Alignment.DEFAULT);
        expected.setRowNumber(5);
        expected.stringCell("RW1",  Alignment.DEFAULT);
        expected.stringCell("Williams, Reggie",  Alignment.DEFAULT);
        expected.stringCell("B",  Alignment.DEFAULT);
        expected.setRowNumber(6);
        expected.stringCell("DM1",  Alignment.DEFAULT);
        expected.stringCell("Mutombo, Dikembe",  Alignment.DEFAULT);
        expected.stringCell("C+",  Alignment.DEFAULT);
        expected.setRowNumber(7);
        expected.stringCell("LE1",  Alignment.DEFAULT);
        expected.stringCell("Ellis, LaPhonso",  Alignment.DEFAULT);
        expected.stringCell("C",  Alignment.DEFAULT);

        test(data, expected.getRows(), "AppleWorks SS");
    }

    @Test
    public void testAspDittoSpreadsheet() {
        final byte[] data = HexDumpUtil.loadByteSampleFromText("""
                .hexdump
                00000000  00 00 00 00 09 09 09 03  16 09 09 09 09 09 09 09  |................|
                00000010  09 09 09 09 09 09 09 09  09 09 09 09 09 09 09 09  |................|
                *
                00000080  09 09 09 43 41 01 00 01  31 00 02 06 00 01 00 00  |...CA...1.......|
                00000090  00 00 00 00 00 01 00 01  02 04 12 00 07 13 4e 46  |..............NF|
                000000a0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                000000b0  00 ff 00 00 00 00 00 00  00 00 02 06 00 01 00 00  |................|
                000000c0  00 00 00 00 00 01 00 01  02 05 12 00 07 13 4e 46  |..............NF|
                000000d0  00 00 01 09 00 00 00 50  00 00 0a 6e 00 00 06 53  |.......P...n...S|
                000000e0  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 01  |................|
                000000f0  00 01 28 00 00 00 00 00  00 00 00 00 00 00 00 00  |..(.............|
                00000100  00 00 00 00 00 00 00 00  00 00 00 00 00 00 00 00  |................|
                *
                00000120  00 00 00 00 00 00 00 00  00 00 00 00 28 7f 5d 00  |............(.].|
                00000130  01 00 0a 19 50 6c 61 63  65 20 74 68 65 0a 19 20  |....Place the.. |
                00000140  70 6f 69 6e 74 65 72 20  0a 19 69 6e 20 63 65 6c  |pointer ..in cel|
                00000150  6c 20 41 03 19 39 2e 17  19 55 73 65 20 74 68 65  |l A..9...Use the|
                00000160  20 44 69 74 74 6f 20 63  6f 6d 6d 61 6e 64 2c 0a  | Ditto command,.|
                00000170  19 20 6f 70 65 6e 2d 61  70 70 09 1a 6c 65 2d 27  |. open-app..le-'|
                00000180  2c 20 74 6f 07 02 2d 27  2c 20 74 6f ff 33 00 02  |, to..-', to.3..|
                00000190  00 0a 19 63 6f 70 79 20  74 68 65 20 0a 19 6c 61  |...copy the ..la|
                000001a0  62 65 6c 20 64 6f 77 0a  19 6e 20 74 68 65 20 77  |bel dow..n the w|
                000001b0  6f 72 04 1a 6b 73 68 05  1a 65 65 74 2e 01 19 01  |or..ksh..eet....|
                000001c0  19 ff 11 00 03 00 01 19  01 19 01 19 01 19 01 19  |................|
                000001d0  01 19 01 19 ff 51 00 04  00 0a 19 50 6c 61 63 65  |.....Q.....Place|
                000001e0  20 74 68 65 0a 19 20 70  6f 69 6e 74 65 72 20 0a  | the.. pointer .|
                000001f0  19 6f 6e 20 63 65 6c 6c  20 43 04 19 31 32 20 17  |.on cell C..12 .|
                00000200  19 55 73 65 20 74 68 65  20 44 69 74 74 6f 20 63  |.Use the Ditto c|
                00000210  6f 6d 6d 61 6e 64 20 0a  19 74 6f 20 63 6f 70 79  |ommand ..to copy|
                00000220  20 74 04 1a 68 65 20 ff  53 00 05 00 0a 19 79 65  | t..he .S.....ye|
                00000230  61 72 20 64 6f 77 6e 0a  19 20 74 68 65 20 77 6f  |ar down.. the wo|
                00000240  72 6b 0a 19 73 68 65 65  74 2e 20 52 65 04 19 70  |rk..sheet. Re..p|
                00000250  65 61 17 1a 74 20 74 68  65 20 70 72 6f 63 65 73  |ea..t the proces|
                00000260  73 20 69 6e 20 63 6f 6c  75 6d 0a 19 6e 73 20 44  |s in colum..ns D|
                00000270  20 61 6e 64 20 06 1a 20  45 20 74 6f ff 3c 00 06  | and .. E to.<..|
                00000280  00 0a 19 73 65 65 20 61  6c 6c 20 74 0a 19 68 65  |...see all t..he|
                00000290  20 6c 65 61 70 20 79 0a  19 65 61 72 73 20 73 74  | leap y..ears st|
                000002a0  61 72 04 19 74 69 6e 0e  1a 67 20 20 77 69 74 68  |ar..tin..g  with|
                000002b0  20 31 39 30 31 2e 01 19  01 19 ff 11 00 07 00 01  | 1901...........|
                000002c0  19 01 19 01 19 01 19 01  19 01 19 01 19 ff 7e 00  |..............~.|
                000002d0  08 00 02 1c 7c 81 0a b9  00 00 00 00 00 00 b4 9d  |....|...........|
                000002e0  40 3d 99 88 00 e2 f9 fe  ff 00 00 f7 fd 00 00 00  |@=..............|
                000002f0  00 00 00 10 40 f5 e3 f9  fe ff 00 00 f7 fd 00 00  |....@...........|
                00000300  00 00 00 00 10 40 f4 ef  fd 00 00 00 00 00 00 00  |.....@..........|
                00000310  00 f2 fd 00 00 00 00 00  00 00 00 f2 ff 00 f4 2d  |...............-|
                00000320  9c 88 00 e2 f9 fe ff 00  00 ec fd 00 00 00 00 00  |................|
                00000330  00 00 00 f2 ff 00 f2 ff  13 54 68 69 73 20 69 73  |.........This is|
                00000340  20 61 20 4c 65 61 70 20  59 65 61 72 f4 ff 8b 00  | a Leap Year....|
                00000350  09 00 82 1a 99 80 00 00  00 00 00 b8 9d 40 f9 fe  |.............@..|
                00000360  00 ff ff f6 fd 00 00 00  00 00 00 f0 3f f4 3d 99  |............?.=.|
                00000370  88 00 e2 f9 fe ff 00 00  f7 fd 00 00 00 00 00 00  |................|
                00000380  10 40 f5 e3 f9 fe ff 00  00 f7 fd 00 00 00 00 00  |.@..............|
                00000390  00 10 40 f4 ef fd 00 00  00 00 00 00 00 00 f2 fd  |..@.............|
                000003a0  00 00 00 00 00 00 00 00  f2 ff 00 f4 2d 9c 88 00  |............-...|
                000003b0  e2 f9 fe ff 00 00 ec fd  00 00 00 00 00 00 00 00  |................|
                000003c0  f2 ff 00 f2 ff 13 54 68  69 73 20 69 73 20 61 20  |......This is a |
                000003d0  4c 65 61 70 20 59 65 61  72 f4 ff 8b 00 0a 00 82  |Leap Year.......|
                000003e0  1a 99 80 00 00 00 00 00  bc 9d 40 f9 fe 00 ff ff  |..........@.....|
                000003f0  f6 fd 00 00 00 00 00 00  f0 3f f4 3d 99 88 00 e2  |.........?.=....|
                00000400  f9 fe ff 00 00 f7 fd 00  00 00 00 00 00 10 40 f5  |..............@.|
                00000410  e3 f9 fe ff 00 00 f7 fd  00 00 00 00 00 00 10 40  |...............@|
                00000420  f4 ef fd 00 00 00 00 00  00 00 00 f2 fd 00 00 00  |................|
                00000430  00 00 00 00 00 f2 ff 00  f4 2d 9c 88 00 e2 f9 fe  |.........-......|
                00000440  ff 00 00 ec fd 00 00 00  00 00 00 00 00 f2 ff 00  |................|
                00000450  f2 ff 13 54 68 69 73 20  69 73 20 61 20 4c 65 61  |...This is a Lea|
                00000460  70 20 59 65 61 72 f4 ff  a5 00 0b 00 82 1a 99 80  |p Year..........|
                00000470  00 00 00 00 00 c0 9d 40  f9 fe 00 ff ff f6 fd 00  |.......@........|
                00000480  00 00 00 00 00 f0 3f f4  44 99 80 00 00 00 00 00  |......?.D.......|
                00000490  00 00 00 e2 f9 fe ff 00  00 f7 fd 00 00 00 00 00  |................|
                000004a0  00 10 40 f5 e3 f9 fe ff  00 00 f7 fd 00 00 00 00  |..@.............|
                000004b0  00 00 10 40 f4 ef fd 00  00 00 00 00 00 00 00 f2  |...@............|
                000004c0  fd 00 00 00 00 00 00 00  00 f2 ff 00 f4 40 9c 88  |.............@..|
                000004d0  13 54 68 69 73 20 69 73  20 61 20 4c 65 61 70 20  |.This is a Leap |
                000004e0  59 65 61 72 e2 f9 fe ff  00 00 ec fd 00 00 00 00  |Year............|
                000004f0  00 00 00 00 f2 ff 00 f2  ff 13 54 68 69 73 20 69  |..........This i|
                00000500  73 20 61 20 4c 65 61 70  20 59 65 61 72 f4 ff ff  |s a Leap Year...|
                00000510  ff                                                |.|
                00000511
                """);

        SpreadsheetCaptureHandler expected = new  SpreadsheetCaptureHandler();
        expected.setRowNumber(1);
        expected.stringCell("Place the", Alignment.DEFAULT);
        expected.stringCell(" pointer ",  Alignment.DEFAULT);
        expected.stringCell("in cell A", Alignment.DEFAULT);
        expected.stringCell("9.", Alignment.DEFAULT);
        expected.stringCell("Use the Ditto command,", Alignment.DEFAULT);
        expected.stringCell(" open-app", Alignment.DEFAULT);
        expected.stringCell("le-', to", Alignment.LEFT);
        expected.stringCell("-', to", Alignment.LEFT);
        expected.setRowNumber(2);
        expected.stringCell("copy the ", Alignment.DEFAULT);
        expected.stringCell("label dow", Alignment.DEFAULT);
        expected.stringCell("n the wor", Alignment.DEFAULT);
        expected.stringCell("ksh", Alignment.LEFT);
        expected.stringCell("eet.", Alignment.LEFT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.setRowNumber(3);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.setRowNumber(4);
        expected.stringCell("Place the", Alignment.DEFAULT);
        expected.stringCell(" pointer ", Alignment.DEFAULT);
        expected.stringCell("on cell C", Alignment.DEFAULT);
        expected.stringCell("12 ", Alignment.DEFAULT);
        expected.stringCell("Use the Ditto command ", Alignment.DEFAULT);
        expected.stringCell("to copy t", Alignment.DEFAULT);
        expected.stringCell("he ", Alignment.LEFT);
        expected.setRowNumber(5);
        expected.stringCell("year down", Alignment.DEFAULT);
        expected.stringCell(" the work", Alignment.DEFAULT);
        expected.stringCell("sheet. Re", Alignment.DEFAULT);
        expected.stringCell("pea", Alignment.DEFAULT);
        expected.stringCell("t the process in colum", Alignment.LEFT);
        expected.stringCell("ns D and ", Alignment.DEFAULT);
        expected.stringCell(" E to", Alignment.LEFT);
        expected.setRowNumber(6);
        expected.stringCell("see all t", Alignment.DEFAULT);
        expected.stringCell("he leap y", Alignment.DEFAULT);
        expected.stringCell("ears star", Alignment.DEFAULT);
        expected.stringCell("tin", Alignment.DEFAULT);
        expected.stringCell("g  with 1901.", Alignment.LEFT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.setRowNumber(7);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.stringCell("", Alignment.DEFAULT);
        expected.setRowNumber(8);
        expected.stringCell("|", Alignment.CENTER);
        expected.emptyCell();
        expected.numberCell("%f", 1901);
        expected.stringFormulaCell("", Alignment.DEFAULT, "@If(C8/4-@Int(C8/4)=0,0,\"\")");
        expected.stringFormulaCell("", Alignment.CENTER, "@If(D8<>0,\"\",\"This is a Leap Year\")");
        expected.setRowNumber(9);
        expected.emptyCells(2);
        expected.numberFormulaCell("%f", 1902, "(C8+1)");
        expected.stringFormulaCell("", Alignment.DEFAULT, "@If(C9/4-@Int(C9/4)=0,0,\"\")");
        expected.stringFormulaCell("", Alignment.CENTER, "@If(D9<>0,\"\",\"This is a Leap Year\")");
        expected.setRowNumber(10);
        expected.emptyCells(2);
        expected.numberFormulaCell("%f", 1903, "(C9+1)");
        expected.stringFormulaCell("", Alignment.DEFAULT, "@If(C10/4-@Int(C10/4)=0,0,\"\")");
        expected.stringFormulaCell("", Alignment.CENTER, "@If(D10<>0,\"\",\"This is a Leap Year\")");
        expected.setRowNumber(11);
        expected.emptyCells(2);
        expected.numberFormulaCell("%f", 1904, "(C10+1)");
        expected.numberFormulaCell("%f", 0, "@If(C11/4-@Int(C11/4)=0,0,\"\")");
        expected.stringFormulaCell("This is a Leap Year", Alignment.CENTER, "@If(D11<>0,\"\",\"This is a Leap Year\")");

        test(data, expected.getRows(), "AppleWorks SS");
    }

    @Test
    public void formulaWithFirstFlagByte80IsKept() {
        // B1 = A1*2; its first flag byte is $80 (a formula with format code 0).
        final byte[] data = new AppleWorksSpreadsheetBuilder(0)
                .row(1).constant(2).formula(4, AppleWorksSpreadsheetBuilder.tokens(
                        AppleWorksSpreadsheetBuilder.ref(-1, 0), 0xf8, AppleWorksSpreadsheetBuilder.number(2)))
                .label("after")
                .build();
        SpreadsheetCaptureHandler expected = new SpreadsheetCaptureHandler();
        expected.setRowNumber(1);
        expected.numberCell("%f", 2);
        expected.numberFormulaCell("%f", 4, "A1*2");
        expected.stringCell("after", Alignment.DEFAULT);
        test(data, expected.getRows(), "AppleWorks SS");
    }

    @Test
    public void functionsWithoutArgumentsDropTheirZeroBytes() {
        // A1 = @Pi*2 and B1 = @True; each function token is followed by three zero bytes.
        final byte[] data = new AppleWorksSpreadsheetBuilder(0)
                .row(1).formula(6.28, AppleWorksSpreadsheetBuilder.tokens(
                        0xc2, 0, 0, 0, 0xf8, AppleWorksSpreadsheetBuilder.number(2)))
                .formula(1, AppleWorksSpreadsheetBuilder.tokens(0xc3, 0, 0, 0))
                .build();
        SpreadsheetCaptureHandler expected = new SpreadsheetCaptureHandler();
        expected.setRowNumber(1);
        expected.numberFormulaCell("%f", 6.28, "@Pi*2");
        expected.numberFormulaCell("%f", 1, "@True");
        test(data, expected.getRows(), "AppleWorks SS");
    }

    @Test
    public void referencesPastColumnZ() {
        // AA1 = AB1+Z1
        final byte[] data = new AppleWorksSpreadsheetBuilder(30)
                .row(1).skip(26).formula(0, AppleWorksSpreadsheetBuilder.tokens(
                        AppleWorksSpreadsheetBuilder.ref(1, 0), 0xf6, AppleWorksSpreadsheetBuilder.ref(-1, 0)))
                .build();
        SpreadsheetCaptureHandler expected = new SpreadsheetCaptureHandler();
        expected.setRowNumber(1);
        expected.emptyCells(26);
        expected.numberFormulaCell("%f", 0, "AB1+Z1");
        test(data, expected.getRows(), "AppleWorks SS v3.0");
    }

    public void test(final byte[] data, final List<Row> expectedRows, final String expectedName) {
        AppleWorksSpreadsheetConverter converter = new AppleWorksSpreadsheetConverter(DataBuffer.wrap(data));
        SpreadsheetCaptureHandler handler = new  SpreadsheetCaptureHandler();
        converter.convert(handler);
        try {
            assertEquals(expectedRows, handler.getRows());
            assertEquals(expectedName, handler.getName());
        } catch (AssertionError e) {
            // Attempt to give a textual difference when it fails
            final String a = expectedRows.stream().map(Record::toString).collect(Collectors.joining("\n"));
            final String b = handler.getRows().stream().map(Record::toString).collect(Collectors.joining("\n"));
            assertEquals(a, b);
        }
    }

    /// Records a row. Cells can just be a starter array that is added to.
    public record Row(int rowNumber, List<Cell> cells) {}
    /// A spreadsheet cell marker interface.
    public interface Cell {}
    /// Represents an empty cell.
    public record EmptyCell() implements Cell {}
    /// Represents a number cell.
    public record NumberCell(String fmt, double value) implements Cell {}
    /// Represents a numeric formula cell.
    public record NumberFormulaCell(String fmt, double value, String expression) implements Cell {}
    /// Represents a string (label) cell.
    public record StringCell(String string, Alignment alignment) implements Cell {}
    /// Represents a string formula cell.
    public record StringFormulaCell(String string, Alignment alignment, String expression) implements Cell {}
    /// Represents a date cell.
    public record DateCell(DateTimeFormatter formatter, LocalDate date) implements Cell {}
    /// Represents a date formula cell.
    public record DateFormulaCell(DateTimeFormatter formatter, LocalDate date, String expression) implements Cell {}

    /// Capture the spreadsheet.
    public static final class SpreadsheetCaptureHandler implements SpreadsheetConverter.EventHandler {
        private final List<Row> rows = new ArrayList<>();
        private String name;
        private Row currentRow;

        /// Get the application name.
        public String getName() {
            return name;
        }

        /// Get the resulting spreadsheet data.
        public List<Row> getRows() {
            return rows;
        }

        /// Indicates the name (and version, if applicable) of the source application.
        @Override
        public void name(String name) {
            this.name = name;
        }

        /// Set the current row number. If the row exists, the cells will be added. If the row does not exist,
        /// this is a new row.  If there is a large gap in rows, all those blank rows should be created.
        @Override
        public void setRowNumber(int rowNumber) {
            while (rows.size() <= rowNumber) {
                rows.add(new Row(rows.size()+1, new ArrayList<>()));
            }
            this.currentRow = rows.getLast();
        }

        /// Add an empty cell.
        @Override
        public void emptyCell() {
            this.currentRow.cells.add(new EmptyCell());
        }

        /// Utility method to add a given number of empty cells.
        public void emptyCells(int count) {
            while (count-- > 0) {
                emptyCell();
            }
        }

        /// Add a cell with a number constant. `fmt` is the format string determined by the converter.
        @Override
        public void numberCell(String fmt, double value) {
            this.currentRow.cells.add(new NumberCell(fmt, value));
        }

        /// Add a cell with a string function and its current value.
        @Override
        public void stringFormulaCell(String string, Alignment alignment, String expression) {
            this.currentRow.cells.add(new StringFormulaCell(string, alignment, expression));
        }

        /// Add a cell with a date value.
        @Override
        public void dateCell(DateTimeFormatter formatter, LocalDate date) {
            this.currentRow.cells.add(new DateCell(formatter, date));
        }

        /// Add a cell with a date function and its current value.
        @Override
        public void dateFormulaCell(DateTimeFormatter formatter, LocalDate date, String expression) {
            this.currentRow.cells.add(new DateFormulaCell(formatter, date, expression));
        }

        /// Add a cell with a number function and its current value.
        @Override
        public void numberFormulaCell(String fmt, double value, String expression) {
            this.currentRow.cells.add(new NumberFormulaCell(fmt, value, expression));
        }

        /// Add a cell with a string value.
        @Override
        public void stringCell(String string, Alignment alignment) {
            this.currentRow.cells.add(new StringCell(string, alignment));
        }
    }
}
