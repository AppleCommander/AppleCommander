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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/// Builds synthetic AppleWorks database (ADB, $19) files for tests.
///
/// The AppleWorks 1.x-3.0 layout follows File Type Note $19: a header of 357 bytes plus 22
/// bytes per category name, 600-byte reports, the standard values record, the data records
/// and $FFFF. The AppleWorks 4 and 5 layout has a 1,098-byte fixed header (up to 60
/// categories), 768-byte reports (each followed by its slot records), then optional category
/// rules, the lookup-file record and single-record layout background lines before the records.
public class AppleWorksDatabaseBuilder {
    private final boolean wide;
    private final List<String> categories = new ArrayList<>();
    private final List<byte[]> records = new ArrayList<>();
    private final List<byte[]> rules = new ArrayList<>();
    private final List<byte[]> background = new ArrayList<>();
    private final List<byte[]> reports = new ArrayList<>();
    private byte[] lookup;
    private int firstRule;
    private int lastRule;

    private AppleWorksDatabaseBuilder(boolean wide, String... categories) {
        this.wide = wide;
        this.categories.addAll(List.of(categories));
        records.add(new byte[] { (byte) 0xff });   // standard values: nothing set
    }

    /// AppleWorks 1.x to 3.0 layout.
    public static AppleWorksDatabaseBuilder classic(String... categories) {
        return new AppleWorksDatabaseBuilder(false, categories);
    }

    /// AppleWorks 4 and 5 layout.
    public static AppleWorksDatabaseBuilder wide(String... categories) {
        return new AppleWorksDatabaseBuilder(true, categories);
    }

    /// Replace the standard values record.
    public AppleWorksDatabaseBuilder standard(Object... entries) {
        records.set(0, body(entries));
        return this;
    }

    /// Add a record. Entries are strings (text), `byte[]` (raw entry bytes),
    /// or `Skip` (skip categories).
    public AppleWorksDatabaseBuilder record(Object... entries) {
        records.add(body(entries));
        return this;
    }

    /// Add a category rule (wide layout only); rules must be added in category order.
    public AppleWorksDatabaseBuilder rule(int category, int... body) {
        if (firstRule == 0) firstRule = category;
        lastRule = category;
        byte[] rule = new byte[body.length + 2];
        rule[0] = (byte) category;
        rule[1] = (byte) body.length;
        for (int i = 0; i < body.length; i++) rule[i + 2] = (byte) body[i];
        rules.add(rule);
        return this;
    }

    /// Add a report of zero bytes. In the wide layout, report byte +682 counts the slot
    /// records that follow it; each is a length byte, then bytes ending with a slot number.
    public AppleWorksDatabaseBuilder report(byte[]... slotRecords) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] report = new byte[wide ? 768 : 600];
        if (wide) report[682] = (byte) slotRecords.length;
        out.writeBytes(report);
        for (byte[] slot : slotRecords) {
            out.write(slot.length);
            out.writeBytes(slot);
        }
        reports.add(out.toByteArray());
        return this;
    }

    /// Set the lookup-file record (wide layout only): header +724 is nonzero and one record,
    /// a length byte and that many bytes, sits between the rules and the background lines.
    public AppleWorksDatabaseBuilder lookup(String pathname) {
        lookup = pathname.getBytes(StandardCharsets.US_ASCII);
        return this;
    }

    /// Add a background text line (wide layout only); the last byte is the screen row.
    public AppleWorksDatabaseBuilder background(String text, int row) {
        byte[] t = text.getBytes(StandardCharsets.US_ASCII);
        byte[] line = new byte[t.length + 2];
        line[0] = (byte) (t.length + 1);
        System.arraycopy(t, 0, line, 1, t.length);
        line[line.length - 1] = (byte) row;
        background.add(line);
        return this;
    }

    public record Skip(int count) {}

    public static Skip skip(int count) {
        return new Skip(count);
    }

    /// An AppleWorks 3 date entry: $C0, two year digits, month letter, two day digits.
    public static byte[] date(String yy, int month, String dd) {
        return ("À" + yy + (char) ('A' + month - 1) + dd).getBytes(StandardCharsets.ISO_8859_1);
    }

    /// An AppleWorks 5.1 date entry: $13, four year digits, month letter, two day characters.
    public static byte[] date4(String yyyy, int month, String dd) {
        return ("\u0013" + yyyy + (char) ('A' + month - 1) + dd).getBytes(StandardCharsets.ISO_8859_1);
    }

    /// A time entry: marker ($D4, or $14 in AppleWorks 5.1), hour letter A (00) to X (23), two minute digits.
    public static byte[] time(int marker, int hour, String mm) {
        return ((char) marker + "" + (char) ('A' + hour) + mm).getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] body(Object... entries) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Object entry : entries) {
            if (entry instanceof Skip s) {
                out.write(0x80 + s.count());
            } else {
                byte[] bytes = entry instanceof byte[] b ? b : ((String) entry).getBytes(StandardCharsets.ISO_8859_1);
                out.write(bytes.length);
                out.writeBytes(bytes);
            }
        }
        out.write(0xff);
        return out.toByteArray();
    }

    public byte[] build() {
        int fixed = wide ? 1098 : 357;
        byte[] header = new byte[fixed + 22 * categories.size()];
        putShort(header, 0, header.length - 2);
        header[35] = (byte) categories.size();
        putShort(header, 36, records.size() - 1);
        header[38] = (byte) reports.size();
        if (wide) {
            header[346] = 40;                // minimum version (AppleWorks 4 and 5 files say 40)
            header[0x15f] = (byte) background.size();
            header[0x1d7] = (byte) firstRule;
            header[0x1d8] = (byte) lastRule;
            header[724] = (byte) (lookup != null ? 1 : 0);
        }
        for (int i = 0; i < categories.size(); i++) {
            byte[] name = categories.get(i).getBytes(StandardCharsets.US_ASCII);
            int at = fixed + 22 * i;
            header[at] = (byte) name.length;
            System.arraycopy(name, 0, header, at + 1, name.length);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(header);
        reports.forEach(out::writeBytes);
        rules.forEach(out::writeBytes);
        if (lookup != null) {
            out.write(lookup.length);
            out.writeBytes(lookup);
        }
        background.forEach(out::writeBytes);
        for (byte[] record : records) {
            out.write(record.length & 0xff);
            out.write(record.length >> 8);
            out.writeBytes(record);
        }
        out.write(0xff);
        out.write(0xff);
        return out.toByteArray();
    }

    private static void putShort(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >> 8);
    }
}
