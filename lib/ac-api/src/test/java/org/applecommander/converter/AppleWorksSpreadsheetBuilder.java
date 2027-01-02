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

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/// Builds synthetic AppleWorks spreadsheet (ASP, $1B) files for tests, following File Type
/// Note $1B: a 300-byte header (SSMinVers at +242), two invalid bytes when SSMinVers is not
/// zero, then row records (length word, row number word, cells, $FF) and $FFFF.
public class AppleWorksSpreadsheetBuilder {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private ByteArrayOutputStream row;
    private int rowNumber;

    public AppleWorksSpreadsheetBuilder(int ssMinVers) {
        byte[] header = new byte[300];
        for (int i = 4; i < 131; i++) header[i] = 9;    // column widths
        header[242] = (byte) ssMinVers;
        out.writeBytes(header);
        if (ssMinVers != 0) out.writeBytes(new byte[2]);
    }

    public AppleWorksSpreadsheetBuilder row(int number) {
        endRow();
        row = new ByteArrayOutputStream();
        rowNumber = number;
        return this;
    }

    public AppleWorksSpreadsheetBuilder skip(int columns) {
        row.write(0x80 + columns);
        return this;
    }

    public AppleWorksSpreadsheetBuilder label(String text) {
        byte[] t = text.getBytes(StandardCharsets.US_ASCII);
        return cell(concat(bytes(0x00), t));
    }

    public AppleWorksSpreadsheetBuilder constant(double value) {
        return cell(concat(bytes(0xa0, 0x00), sane(value)));
    }

    /// A value formula cell. Flag byte 1 is $80 (formula, format code 0); flag byte 2 has
    /// bit 7 set as AppleWorks writes for formulas.
    public AppleWorksSpreadsheetBuilder formula(double value, int... expression) {
        return cell(concat(bytes(0x80, 0x80), sane(value), bytes(expression)));
    }

    private AppleWorksSpreadsheetBuilder cell(byte[] cell) {
        row.write(cell.length);
        row.writeBytes(cell);
        return this;
    }

    private void endRow() {
        if (row == null) return;
        row.write(0xff);
        byte[] body = row.toByteArray();
        int length = body.length + 2;
        out.write(length & 0xff);
        out.write(length >> 8);
        out.write(rowNumber & 0xff);
        out.write(rowNumber >> 8);
        out.writeBytes(body);
        row = null;
    }

    public byte[] build() {
        endRow();
        out.write(0xff);
        out.write(0xff);
        return out.toByteArray();
    }

    /// Formula token for a number constant.
    public static int[] number(double value) {
        byte[] s = sane(value);
        int[] token = new int[9];
        token[0] = 0xfd;
        for (int i = 0; i < 8; i++) token[i + 1] = s[i] & 0xff;
        return token;
    }

    /// Formula token for a relative cell reference.
    public static int[] ref(int columnOffset, int rowOffset) {
        return new int[] { 0xfe, columnOffset & 0xff, rowOffset & 0xff, (rowOffset >> 8) & 0xff };
    }

    /// Join formula tokens.
    public static int[] tokens(Object... parts) {
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        for (Object part : parts) {
            if (part instanceof int[] a) for (int b : a) t.write(b);
            else t.write((Integer) part);
        }
        byte[] b = t.toByteArray();
        int[] result = new int[b.length];
        for (int i = 0; i < b.length; i++) result[i] = b[i] & 0xff;
        return result;
    }

    private static byte[] sane(double value) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putDouble(value).array();
    }

    private static byte[] bytes(int... values) {
        byte[] b = new byte[values.length];
        for (int i = 0; i < values.length; i++) b[i] = (byte) values[i];
        return b;
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] p : parts) o.writeBytes(p);
        return o.toByteArray();
    }
}
