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
package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** AppleWorks GS spreadsheets ($51/$8010) show as CSV, built from synthetic files. */
public class AppleWorksGSSpreadSheetFileFilterTest {

    @Test
    public void labelsNumbersAndGapsBecomeCsv() {
        byte[] file = new Sheet()
                .label(1, 1, "Item").label(1, 2, "Cost")
                .label(2, 1, "Café \"Bleu\"").number(2, 2, 12.5)
                .number(4, 3, -0.25)
                .build();

        assertEquals("""
                "Item","Cost"
                "Café ""Bleu\"\"\",12.5

                ,,-0.25
                """, csv(file));
    }

    @Test
    public void formulasShowAsAppleWorksGsShowsThem() {
        byte[] file = new Sheet()
                .number(1, 1, 1).number(2, 1, 2).number(3, 1, 3)
                .formula(4, 1, 6, sumOfA1toA3AtA4())
                .formula(2, 2, 5, b1Times2PlusAbsoluteC1AtB2())
                .textFormula(3, 2, "A2", concatAAndA2())
                .build();

        assertEquals("""
                1
                2,"=B1*2+$C$1"
                3,"=Concat(""A"",A2)"
                "=Sum(A1..A3)"
                """, csv(file));
    }

    @Test
    public void sevenHundredAndSecondColumnIsZZ() {
        assertEquals("Z", AppleWorksGSFormula.columnName(26));
        assertEquals("AA", AppleWorksGSFormula.columnName(27));
        assertEquals("ZZ", AppleWorksGSFormula.columnName(702));
    }

    @Test
    public void extendedNumbersRoundTrip() {
        for (double value : new double[] { 0, 1, -1, 12.5, 1e-9, 123456789.125, -3.0e200 }) {
            byte[] bytes = extended(value);
            assertEquals(value, AppleWorksGSSpreadSheetFileFilter.extended(bytes, 0), 0.0, () -> "value " + value);
        }
    }

    @Test
    public void extendedNumbersAreRoundedOnce() {
        // 1 + $401 / 2^63: the bits below the 53 kept are just over half, so the value rounds up.
        byte[] bytes = { 0x01, 0x04, 0, 0, 0, 0, 0, (byte) 0x80, (byte) 0xff, 0x3f };
        assertEquals(Math.nextUp(1.0), AppleWorksGSSpreadSheetFileFilter.extended(bytes, 0), 0.0);
        // Exactly half: ties to even, so 1 + $400 / 2^63 stays 1.
        bytes[1] = 0x04;
        bytes[0] = 0x00;
        assertEquals(1.0, AppleWorksGSSpreadSheetFileFilter.extended(bytes, 0), 0.0);
        // A significand without its top bit set (denormalized) is still read.
        byte[] half = { 0, 0, 0, 0, 0, 0, 0, 0x40, (byte) 0xff, 0x3f };
        assertEquals(0.5, AppleWorksGSSpreadSheetFileFilter.extended(half, 0), 0.0);
    }

    @Test
    public void formulaTextConstantsUseTheIIgsCharacterSet() {
        Formula f = new Formula();
        int cafe = f.string("Café");
        f.code(0x09, cafe);
        byte[] file = new Sheet().textFormula(1, 1, "Café", f.build()).build();
        assertEquals("\"=\"\"Café\"\"\"\n", csv(file));
    }

    @Test
    public void prodosRoutesTheSpreadsheetToThisFilter() throws Exception {
        byte[] sheet = new Sheet().label(1, 1, "Hi").number(1, 2, 3).build();
        FileEntry entry = prodosFile(0x51, 0x8010, sheet);

        assertInstanceOf(AppleWorksGSSpreadSheetFileFilter.class, entry.getSuggestedFilter());
        assertEquals("\"Hi\",3\n", new String(entry.getSuggestedFilter().filter(entry), StandardCharsets.UTF_8));
        assertEquals("SHEET.csv", entry.getSuggestedFilter().getSuggestedFileName(entry));
    }

    @Test
    public void otherAuxTypesAndDamagedFilesAreNotReadAsSpreadsheets() throws Exception {
        assertFalse(prodosFile(0x51, 0x0000, new byte[600]).getSuggestedFilter() instanceof AppleWorksGSSpreadSheetFileFilter);

        byte[] damaged = new Sheet().label(1, 1, "Hi").build();
        damaged[0x11C] ^= 1;	// body length no longer matches
        assertThrows(IllegalArgumentException.class, () -> AppleWorksGSSpreadSheetFileFilter.read(damaged));
    }

    // ---- helpers

    /** The filter's output, through a ProDOS file entry, as acx export and the viewers get it. */
    private static String csv(byte[] file) {
        try {
            FileEntry entry = prodosFile(0x51, 0x8010, file);
            return new String(entry.getSuggestedFilter().filter(entry), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static FileEntry prodosFile(int filetype, int auxtype, byte[] data) throws Exception {
        var source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "new-disk").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create("t.po", "TEST", device)[0];
        FileEntry entry = disk.createFile();
        entry.setFilename("SHEET");
        entry.setFiletype(ProdosFormatDisk.getFiletype(filetype));
        entry.setFileData(data);
        ((com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry) entry).setAuxiliaryType(auxtype);
        return entry;
    }

    /** =Sum(A1..A3) in A4: two relative references (3 and 1 rows up), Sum token, range, close. */
    private static byte[] sumOfA1toA3AtA4() {
        Formula f = new Formula();
        int range = f.reference(0x00, 3, 0);
        f.reference(0x00, 1, 0);
        f.code(10 + 18).code(0x05, range).code(0x5D);
        return f.build();
    }
    /** =B1*2+$C$1 in B2: B1 one row up, the constant 2 as typed, $C$1 absolute. */
    private static byte[] b1Times2PlusAbsoluteC1AtB2() {
        Formula f = new Formula();
        int b1 = f.reference(0x00, 1, 0);
        int c1 = f.reference(0x02 | 0x08, 1, 3);
        int two = f.number(2, "2");
        f.code(0x01, b1).code(0x64).code(0x02, two).code(0x5E).code(0x65).code(0x01, c1).code(0x5E);
        return f.build();
    }
    /** =Concat("A",A2) in B3: a text constant and A2 (one row up, one column left). */
    private static byte[] concatAAndA2() {
        Formula f = new Formula();
        int a2 = f.reference(0x00, 1, 1);
        int a = f.string("A");
        f.code(10 + 48).code(0x09, a).code(0x07).code(0x01, a2).code(0x5D);
        return f.build();
    }

    /** Builds a compiled formula: header, references, constants, tokens, end token, even padding. */
    private static class Formula {
        private final ByteArrayOutputStream references = new ByteArrayOutputStream();
        private final ByteArrayOutputStream constants = new ByteArrayOutputStream();
        private final ByteArrayOutputStream code = new ByteArrayOutputStream();

        int reference(int flags, int row, int column) {
            int offset = 4 + references.size();
            references.write(flags);
            word(references, row);
            word(references, column);
            return offset;
        }
        int number(double value, String typed) {
            int offset = constants.size();
            constants.writeBytes(extended(value));
            constants.write(typed.length());
            constants.writeBytes(typed.getBytes(StandardCharsets.US_ASCII));
            if (constants.size() % 2 != 0) constants.write(0);
            return offset;
        }
        int string(String text) {
            int offset = constants.size();
            constants.write(text.length());
            constants.writeBytes(macRoman(text));
            if (constants.size() % 2 != 0) constants.write(0);
            return offset;
        }
        Formula code(int token) {
            code.write(token);
            return this;
        }
        Formula code(int token, int operand) {
            code.write(token);
            word(code, operand);
            return this;
        }
        byte[] build() {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int constantOffset = 4 + references.size();
            word(out, constantOffset + constants.size());
            word(out, constantOffset);
            out.writeBytes(references.toByteArray());
            out.writeBytes(constants.toByteArray());
            out.writeBytes(code.toByteArray());
            out.write(0x00);
            if (out.size() % 2 != 0) out.write(0);
            return out.toByteArray();
        }
    }

    /** Builds an AppleWorks GS spreadsheet file in the layout the filter documents. */
    private static class Sheet {
        private final ByteArrayOutputStream records = new ByteArrayOutputStream();
        private int lastRow, lastColumn;

        Sheet label(int row, int column, String text) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            data.writeBytes(new byte[] { 0x00, 0x03, 0x02, 0x00, 0x00 });
            byte[] bytes = macRoman(text);
            data.write(bytes.length);
            data.writeBytes(bytes);
            if (data.size() % 2 != 0) data.write(0);
            return record(row, column, data);
        }
        Sheet number(int row, int column, double value) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            data.writeBytes(new byte[] { 0x00, 0x23, 0x02, 0x00, 0x0A });
            data.writeBytes(extended(value));
            return record(row, column, data);
        }
        Sheet formula(int row, int column, double value, byte[] compiled) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            data.writeBytes(new byte[] { 0x00, 0x63, 0x02, 0x00, 0x0A });
            data.writeBytes(extended(value));
            data.writeBytes(compiled);
            return record(row, column, data);
        }
        Sheet textFormula(int row, int column, String value, byte[] compiled) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] bytes = macRoman(value);
            data.writeBytes(new byte[] { 0x00, 0x43, 0x02, 0x00, (byte) bytes.length });
            data.writeBytes(bytes);
            data.writeBytes(compiled);
            return record(row, column, data);
        }
        private Sheet record(int row, int column, ByteArrayOutputStream data) {
            word(records, row);
            word(records, column);
            word(records, 6 + data.size());
            records.writeBytes(data.toByteArray());
            lastRow = Math.max(lastRow, row);
            lastColumn = Math.max(lastColumn, column);
            return this;
        }
        byte[] build() {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.writeBytes(new byte[0x166]);
            word(out, 0);					// no column-width table
            out.writeBytes(new byte[4]);	// zero dword
            word(out, lastRow);
            word(out, lastColumn);
            int blockLength = 4 + records.size() + 4;
            word(out, blockLength & 0xffff);
            word(out, blockLength >>> 16);
            out.writeBytes(records.toByteArray());
            out.writeBytes(new byte[4]);	// trailer
            byte[] file = out.toByteArray();
            int body = file.length - 0x120;
            file[0x11C] = (byte) body;
            file[0x11D] = (byte) (body >> 8);
            file[0x11E] = (byte) (body >> 16);
            file[0x11F] = (byte) (body >> 24);
            return file;
        }
    }

    private static byte[] macRoman(String text) {
        return text.getBytes(java.nio.charset.Charset.forName("x-MacRoman"));
    }
    static byte[] extended(double value) {
        byte[] out = new byte[10];
        if (value == 0) return out;
        long bits = Double.doubleToLongBits(value);
        long significand = ((bits & ((1L << 52) - 1)) | (1L << 52)) << 11;
        int exponent = Math.getExponent(value) + 16383;
        for (int i = 0; i < 8; i++) out[i] = (byte) (significand >>> (8 * i));
        int word = exponent | (value < 0 ? 0x8000 : 0);
        out[8] = (byte) word;
        out[9] = (byte) (word >> 8);
        return out;
    }
    private static void word(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }
}
