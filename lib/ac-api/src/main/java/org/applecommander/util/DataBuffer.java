/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2025 by Robert Greene and others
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
package org.applecommander.util;

import com.google.common.base.Strings;

import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;
import java.util.function.IntPredicate;

/// A `DataBuffer` is a bunch of bytes with Apple II knowledge.
/// This shares the technical details as well as the actual image data
/// across all components in the application.
///
/// There are two sets of accessors:
///
/// * `get`/`put` access the buffer via an index (explicit positioning); and
/// * `read`/`write` that navigate via position. Note that read and write
///   can overrun the buffer and generate an error.
///
/// Creational patterns are via the `wrap` methods for existing data
/// or via the `create` method.
public class DataBuffer {
    private static final int[] BIT_MASKS = { 0x01, 0x02, 0x04, 0x08, 0x10, 0x20, 0x40, 0x80 };

    private ByteBuffer buffer;

    public static DataBuffer wrap(byte[] data) {
        return wrap(data, 0, data.length);
    }
    public static DataBuffer wrap(byte[] data, int offset, int length) {
        DataBuffer dbuf = new DataBuffer();
        dbuf.buffer = ByteBuffer.wrap(data, offset, length);
        dbuf.buffer.order(ByteOrder.LITTLE_ENDIAN);
        return dbuf;
    }
    public static DataBuffer wrap(int... bytes) {
        byte[] data = new byte[bytes.length];
        for (int i=0; i<bytes.length; i++) {
            data[i] = (byte) bytes[i];
        }
        return wrap(data);
    }
    public static DataBuffer create(int size) {
        byte[] data = new byte[size];
        return wrap(data);
    }
    public static DataBuffer resize(DataBuffer source, int newSize) {
        DataBuffer dbuf = create(newSize);
        if (source.limit() > newSize) {
            dbuf.put(0, source.slice(0, newSize));
        }
        else {
            dbuf.put(0, source);
        }
        return dbuf;
    }
    public static DataBuffer concat(DataBuffer... buffers) {
        int size = 0;
        for (DataBuffer buffer : buffers) size+= buffer.limit();
        DataBuffer data = create(size);
        for (DataBuffer buffer : buffers) {
            data.write(buffer);
        }
        return data;
    }

    private DataBuffer() {
        // prevent construction
    }

    // UTILITY METHODS

    public DataBuffer slice(int offset, int length) {
        DataBuffer dbuf = new DataBuffer();
        dbuf.buffer = buffer.slice(offset, length);
        dbuf.buffer.order(ByteOrder.LITTLE_ENDIAN);
        return dbuf;
    }
    public int limit() {
        return this.buffer.limit();
    }
    public void limit(int newLimit) {
        this.buffer.limit(newLimit);
    }
    public boolean matches(int offset, byte... data) {
        byte[] match = new byte[data.length];
        get(offset, match);
        return Arrays.equals(data, match);
    }
    @Override
    public boolean equals(Object obj) {
        if (obj instanceof DataBuffer that) {
            if (this.limit() == that.limit()) {
                for (int i=0; i<this.limit(); i++) {
                    if (this.getUnsignedByte(i) != that.getUnsignedByte(i)) {
                        return false;
                    }
                }
                return true;
            }
        }
        return false;
    }
    /**
     * A utility method to pull the buffer as bytes.
     */
    public byte[] asBytes() {
        byte[] data = new byte[limit()];
        get(0, data);
        return data;
    }
    public void fill(int value) {
        for (int i=0; i<limit(); i++) {
            this.buffer.put(i, (byte)value);
        }
    }

    /**
     * Test the entire `ByteBuffer` against the condition.
     * This can be useful in pulling out a specific slice of data and checking the contents.
     */
    public boolean matches(IntPredicate predicate) {
        Objects.requireNonNull(predicate);
        for (int i=0; i<limit(); i++) {
            int b = getUnsignedByte(i);
            if (!predicate.test(b)) {
                return false;
            }
        }
        return true;
    }

    /// Search a sequence of bytes and locate the starting position of a search sequence.
    public Optional<Integer> scan(final byte[] marker, final int start) {
        return scan(marker, 0xff, start);
    }

    /// Search a sequence of bytes and locate the starting position of a search sequence masking both
    /// the marker and the buffer. This can be used to look for strings that may (or may not) have the
    /// high bit on.
    public Optional<Integer> scan(final byte[] marker, final int mask, final int start) {
        Objects.requireNonNull(marker);
        State state = State.SEARCHING;
        int mark = -1;
        int offset = -1;
        for (int pos = start; pos < limit() + marker.length; pos++) {
            int b = this.buffer.get(pos % limit()) & mask;
            switch (state) {
                case SEARCHING:
                    if (b == (marker[0] & mask)) {
                        state = State.SCANNING;
                        mark = pos;
                        offset = 1;
                    }
                    break;
                case SCANNING:
                    if (b == (marker[offset] & mask)) {
                        offset++;
                    } else {
                        state = State.SEARCHING;
                        pos = mark;	// reset to old position
                        mark = offset = -1;
                    }
            }
            if (offset > 0 && offset == marker.length) {
                return Optional.of(mark);
            }
        }
        return Optional.empty();
    }
    /** Internal enum utilized by the scan method. */
    private enum State {
        SEARCHING, SCANNING
    }

    // TESTING FUNCTIONS

    public boolean testUnsignedByte(final int index, final int... expecteds) {
        int actual = getUnsignedByte(index);
        for (int expected : expecteds) {
            if (actual == expected) {
                return true;
            }
        }
        return false;
    }
    public boolean testForFixedLengthString(final int index, final int length) {
        for (int i=0; i<length; i++) {
            int ch = getUnsignedByte(index+i);
            if (ch < ' ' || ch > 0x7f) {
                return false;
            }
        }
        return true;
    }

    // GET/PUT RELATED FUNCTIONS

    public int getUnsignedByte(int index) {
        return Byte.toUnsignedInt(this.buffer.get(index));
    }
    /// A safer mechanism to get a value with a fallback/default value.
    public int getUnsignedByte(int index, int fallback) {
        if (index >= limit()) {
            return fallback;
        }
        return getUnsignedByte(index);
    }
    public int getSignedShort(int index) { return this.buffer.getShort(index); }
    public int getUnsignedShort(int index) {
        return Short.toUnsignedInt(this.buffer.getShort(index));
    }
    /// Retrieve a 3 byte number (as in ProDOS EOF values). Bytes are little endian.
    public int getUnsignedShort3(int index) {
        return getUnsignedByte(index) | getUnsignedByte(index+1)<<8 | getUnsignedByte(index+2)<<16;
    }
    public int getUnsignedShortBE(int index) {
        this.buffer.order(ByteOrder.BIG_ENDIAN);
        int value = getUnsignedShort(index);
        this.buffer.order(ByteOrder.LITTLE_ENDIAN);
        return value;
    }
    public int getInt(int index) {
        return this.buffer.getInt(index);
    }
    public int getIntBE(int index) {
        this.buffer.order(ByteOrder.BIG_ENDIAN);
        int value = getInt(index);
        this.buffer.order(ByteOrder.LITTLE_ENDIAN);
        return value;
    }
    public void get(int position, byte[] data) {
        // Hopefully this is a bridge method and can be removed over time
        this.buffer.get(position, data);
    }
    /// Convert an Applesoft real to a Java double.
    ///
    /// (Applesoft)
    ///
    /// `EEEEEEEE SFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF`
    ///
    /// (double)
    ///
    /// `SEEEEEEE EEEEFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF`
    ///
    /// The mapping will result in setting the following double bits:
    ///
    /// `S000EEEE EEEEFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFF00000 00000000 00000000`
    /// @see "Applesoft: Internals"
    /// @see <a href="https://en.wikipedia.org/wiki/Double-precision_floating-point_format">Double-precision</a>
    public double getApplesoftReal(int index) {
        // Need to convert from the bias of 128 to the bias of 1023
        long exponent = 1022 + (getUnsignedByte(index) - 128);
        // Sign flips place
        long signBit = (getUnsignedByte(index+1) & 0x80) >> 7;
        // Mantissa is only 39 bits
        long mantissa = getIntBE(index+1) & 0x7fffffff;
        return Double.longBitsToDouble((signBit << 63) | (exponent << 52) | (mantissa << 21));
    }
    public String getFixedLengthString(int index, int length) {
        if (length == 0) {
            return "";
        }
        byte[] s = new byte[length];
        this.buffer.get(index, s);
        for (int i=0; i<length; i++) {
            s[i] &= 0x7f;
        }
        return new String(s);
    }
    public void putFixedLengthString(int index, int length, String value, boolean setHighBit) {
        value = Strings.padEnd(value, length, ' ');
        byte[] data = value.getBytes();
        if (setHighBit) {
            for (int i=0; i<length; i++) {
                data[i] = (byte)(data[i] | 0x80);
            }
        }
        this.buffer.put(index, data, 0, length);
    }
    public String getPascalString(int index) {
        int length = getUnsignedByte(index);
        return getFixedLengthString(index+1, length);
    }
    public void putPascalString(int index, int maxLength, String value, boolean setHighBit) {
        if (value.length() > maxLength) {
            value = value.substring(0, maxLength);
        }
        putByte(index, value.length());
        for (int i = 0; i < maxLength; i++) {
            putByte(index + 1 + i, 0);
        }
        putFixedLengthString(index+1, value.length(), value, setHighBit);
    }
    /// Read a zero terminated string with a maximum length.
    public String getZeroTerminatedString(int offset, int maxLength) {
        StringWriter sw = new StringWriter();
        for (int i=0; i<maxLength; i++) {
            int ch = getUnsignedByte(offset+i);
            if (ch == 0) break;
            sw.write(ch);
        }
        return sw.toString();
    }
    /// Set a zero terminated string and blank out all data up to the `maxLength`.
    public void putZeroTerminatedString(int offset, int maxLength, String value) {
        for (int i=0; i<maxLength; i++) {
            if (i < value.length()) {
                putByte(offset+i, value.charAt(i));
            }
            else {
                putByte(offset+i, 0);
            }
        }
    }
    /// Extract a Pascal date. If the date is not set (all zeroes)
    /// this returns a `null`.
    ///
    /// | Bits | Description | Range |
    /// | :---: | :--- | :---: |
    /// | 0..3 | Month | 1..12 |
    /// | 4..8 | Day | 1..31 |
    /// | 9..15 | Year | 0..99 |
    public Date getPascalDate(int offset) {
        int pascalDate = getUnsignedShort(offset);
        if (pascalDate == 0) {
            return null;
        }
        int month =  (pascalDate & 0x000f) - 1;
        int day =   (pascalDate & 0x01f0) >> 4;
        int year =  (pascalDate & 0xfe00) >> 9;
        if (year < 50) year+= 2000;
        if (year < 100) year+= 1900;
        GregorianCalendar gc = new GregorianCalendar(year, month, day);
        return gc.getTime();
    }
    /// Set a Pascal date. If a `null` date is given, sets a value of `$0000`.
    ///
    /// | Bits | Description | Range |
    /// | :---: | :--- | :---: |
    /// | 0..3 | Month | 1..12 |
    /// | 4..8 | Day | 1..31 |
    /// | 9..15 | Year | 0..99 |
    public void putPascalDate(int offset, Date date) {
        if (date == null) {
            putUnsignedShort(offset, 0);
            return;
        }
        GregorianCalendar gc = new GregorianCalendar();
        gc.setTime(date);
        int month = gc.get(Calendar.MONTH) + 1;
        int day = gc.get(Calendar.DAY_OF_MONTH);
        int year = gc.get(Calendar.YEAR) % 100;
        int pascalDate = (month & 0x000f)
                | ((day << 4) & 0x01f0)
                | ((year << 9) & 0xfe00);
        putUnsignedShort(offset, pascalDate);
    }
    public void put(int offset, DataBuffer data) {
        this.buffer.put(offset, data.buffer, 0, data.buffer.limit());
    }
    public void putByte(int offset, int value) {
        this.buffer.put(offset, (byte)value);
    }
    public void putBytes(int offset, int... values) {
        for (int value : values) {
            putByte(offset++, value);
        }
    }
    public void putUnsignedShort(int offset, int value) {
        this.buffer.putShort(offset, (short)(value & 0xffff));
    }
    public void putUnsignedShortBE(int offset, int value) {
        this.buffer.order(ByteOrder.BIG_ENDIAN);
        this.buffer.putShort(offset, (short)(value & 0xffff));
        this.buffer.order(ByteOrder.LITTLE_ENDIAN);
    }
    public void putShort(int offset, short value) {
        this.buffer.putShort(offset, value);
    }
    /// Extract a nibble from the byte.
    public int getNibble(int offset, boolean highNibble) {
        if (highNibble) {
            return (getUnsignedByte(offset) >> 4) & 0x0f;
        }
        return getUnsignedByte(offset) & 0x0f;
    }
    /// Set a nibble for the byte.
    public void putNibble(int offset, boolean highNibble, int nibbleValue) {
        int value = getUnsignedByte(offset);
        if (highNibble) {
            value &= 0x0f;
            value |= (nibbleValue << 4);
        }
        else {
            value &= 0xf0;
            value |= nibbleValue;
        }
        putByte(offset, value);
    }
    /**
     * Determine if a specific bit is set.
     */
    public boolean isBitSet(int index, int bit) {
        return (getUnsignedByte(index) & BIT_MASKS[bit]) != 0;
    }
    /// Set a specific bit in a byte.
    public void putBit(int index, int bit, boolean bitValue) {
        int byteValue = getUnsignedByte(index);
        if (bitValue) {
            byteValue |= BIT_MASKS[bit];
        }
        else {
            byteValue &= (BIT_MASKS[bit] ^ 0xff);
        }
        putByte(index, byteValue);
    }
    /// Decode a ProDOS formatted date. This can return null if the date is all `$0000 0000`.
    public Date getProdosDate(int offset) {
        int ymd = getUnsignedShort(offset);
        if (ymd == 0) return null;
        int hm = getUnsignedShort(offset+2);

        int day = ymd & 0x001f;				    // bits 0-4
        int month = ((ymd & 0x01e0) >> 5) - 1;	// bits 5-8
        int year = (ymd & 0xfe00) >> 9;		    // bits 9-15
        int minute = hm & 0x003f;				// bits 0-5
        int hour = (hm & 0x1f00) >> 8;			// bits 8-12

        if (year < 50) year+= 2000;
        if (year < 100) year+= 1900;

        GregorianCalendar gc = new GregorianCalendar(year, month, day, hour, minute);
        return gc.getTime();
    }

    // READ/WRITE RELATED METHODS

    public boolean hasRemaining() {
        return this.buffer.hasRemaining();
    }
    public int remainingBytes() {
        return limit() - position();
    }
    public int position() {
        return this.buffer.position();
    }
    public void position(int n) {
        this.buffer.position(n);
    }
    public int peekUnsignedByte() {
        return Byte.toUnsignedInt(this.buffer.get(position()));
    }
    public int readSignedByte() {
        return this.buffer.get();
    }
    public int readUnsignedByte() {
        return Byte.toUnsignedInt(this.buffer.get());
    }
    public int readSignedShort() {
        return this.buffer.getShort();
    }
    public int readUnsignedShort() {
        return Short.toUnsignedInt(this.buffer.getShort());
    }
    /** Read an short but in big endian format. Used for marker bytes so they "look" as expected in program code. */
    public int readUnsignedShortBE() {
        this.buffer.order(ByteOrder.BIG_ENDIAN);
        int value = readUnsignedShort();
        this.buffer.order(ByteOrder.LITTLE_ENDIAN);
        return value;
    }
    public void read(byte[] data) {
        this.buffer.get(data);
    }
    public int readInt() {
        return this.buffer.getInt();
    }
    /** Read an int but in big endian format. Used for marker bytes so they "look" as expected in program code. */
    public int readIntBE() {
        this.buffer.order(ByteOrder.BIG_ENDIAN);
        int value = readInt();
        this.buffer.order(ByteOrder.LITTLE_ENDIAN);
        return value;
    }
    public DataBuffer readBuffer(int length) {
        DataBuffer buf = slice(position(), length);
        this.buffer.position(position()+length);
        return buf;
    }
    public String readFixedLengthString(int length) {
        byte[] s = new byte[length];
        this.buffer.get(s);
        return new String(s);
    }
    /// Read a Pascal string from a fixed-size area. Advances read pointer past the buffer.
    public String readPascalString(int maxLength) {
        int startingPosition = position();
        int length = readUnsignedByte();
        assert(length < maxLength);
        byte[] s = new byte[length];
        this.buffer.get(s);
        this.position(startingPosition+maxLength);
        return new String(s);
    }
    /// Read a Pascal string from the buffer. Advance read pointer past the string.
    public String readPascalString() {
        int length = readUnsignedByte();
        byte[] s = new byte[length];
        this.buffer.get(s);
        return new String(s);
    }
    /// Read a SANE formatted number from the buffer and return it
    /// as a Java double datatype.  Fortunately, SANE is the IEEE 754
    /// format which _is_ Java's double datatype.
    ///
    /// The SANE/IEEE 754 format is set up as such:
    ///
    /// ```
    /// E SSSSSSSSSSS FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF...F
    /// 0 1........11 12....................................63
    /// ```
    ///
    /// Where `E` is the sign bit, `S` is the exponent bits and `F` is the
    /// fraction bits.  The format is discussed within the Double class
    /// documentation and around the web.  Be aware that the fraction
    /// bits are base 2.  Meaning that a fraction of .101 is, in reality,
    /// a binary fraction.  In decimal, this is 1/2 + 0/4 + 1/8 = 5/8
    /// or .625.
    ///
    /// @see [an example](http://www.psc.edu/general/software/packages/ieee/ieee.html)
    public double readSANEDouble() {
        // We rely on the ByteBuffer fully respecting endianness of the input
        return this.buffer.getDouble();
    }
    public void write(DataBuffer value) {
        this.buffer.put(value.buffer);
    }
    public void writeByte(int value) {
        this.buffer.put((byte)value);
    }
    public void writeShort(int value) {
        this.buffer.putShort((short)value);
    }
    public void writeInt(int value) {
        this.buffer.putInt(value);
    }
    public void writeIntBE(int value) {
        this.buffer.order(ByteOrder.BIG_ENDIAN);
        this.buffer.putInt(value);
        this.buffer.order(ByteOrder.LITTLE_ENDIAN);
    }
    public void writeFixedLengthString(String value, int length) {
        if (value.length() > length) {
            value = value.substring(0, length);
        }
        while (value.length() < length) {
            value += " ";
        }
        this.buffer.put(value.getBytes());
    }
}
