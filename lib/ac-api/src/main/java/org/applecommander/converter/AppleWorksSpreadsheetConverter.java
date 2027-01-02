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

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import static org.applecommander.converter.AppleWorksCommon.makeVersionText;

/// Converts an AppleWorks Spreadsheet (AWS) document to a spreadsheet event stream.
public class AppleWorksSpreadsheetConverter implements SpreadsheetConverter {
    /// This should max the number of decimal points to be 8 while dropping off all trailing zero digits.
    public static final DecimalFormat NUMBER_FORMAT = new DecimalFormat("0.########");
    private final DataBuffer data;
    private int currentRow;
    private int currentColumn;

    public AppleWorksSpreadsheetConverter(FileEntry fileEntry) {
        this(fileEntry.getDataFork());
    }
    public AppleWorksSpreadsheetConverter(DataBuffer data) {
        this.data = data;
    }

    @Override
    public void convert(EventHandler handler) {
        data.position(0);
        currentRow = 0;
        DataBuffer header = data.readBuffer(300);
        int ssMinVersion = header.getUnsignedByte(242);
        if (ssMinVersion != 0) {
            // AW 3.0 the first two bytes are invalid
            data.readUnsignedShort();
        }
        handler.name(makeVersionText("AppleWorks SS", ssMinVersion));
        while (true) {
            int length = data.readUnsignedShort();
            if (length == 0xffff) {
                break;
            }
            DataBuffer rowData = data.readBuffer(length);
            int rowNumber = rowData.readUnsignedShort();
            currentRow = rowNumber;
            handler.setRowNumber(rowNumber);
            convertRow(handler, rowData);
        }
    }

    public void convertRow(EventHandler handler, DataBuffer data) {
        currentColumn = 0;
        while (true) {
            int control = data.readUnsignedByte();
            if (control == 0xff) {
                break;
            }
            else if (control >= 0x80) {
                int blankCells = control - 0x80;
                currentColumn += blankCells;
                while (blankCells-- > 0) {
                    handler.emptyCell();
                }
            }
            else {
                DataBuffer cellData = data.readBuffer(control);
                convertCell(handler, cellData);
                currentColumn++;
            }
        }
    }

    public final int VALUE_CONSTANT_MASK =   0b1010000011100000;
    public final int VALUE_CONSTANT_CODE =   0b1010000000000000;
    public final int VALUE_LABEL_MASK =      0b1010000010001000;
    public final int VALUE_LABEL_CODE =      0b1000000010001000;
    public final int VALUE_FORMULA_MASK =    0b1010000010000000;
    public final int VALUE_FORMULA_CODE =    0b1000000010000000;
    public final int PROPAGATED_LABEL_MASK = 0b10100000;
    public final int PROPAGATED_LABEL_CODE = 0b00100000;
    public final int REGULAR_LABEL_MASK =    0b11100000;
    public final int REGULAR_LABEL_CODE =    0b00000000;

    public void convertCell(EventHandler handler, DataBuffer data) {
        int flag1 = data.readUnsignedByte();
        if (flag1 >= 0x80) {
            // Value cells
            int flag2 = data.readUnsignedByte();
            int flag = flag1 << 8 | flag2;
            boolean mayBeDate = (flag1 & 0b111) == 0x07;
            if ((flag & VALUE_CONSTANT_MASK) == VALUE_CONSTANT_CODE) {
                if (mayBeDate) {
                    convertDateConstant(handler, flag1, flag2, data);
                }
                else {
                    convertValueConstant(handler, flag1, flag2, data);
                }
            }
            else if ((flag & VALUE_LABEL_MASK) == VALUE_LABEL_CODE) {
                convertValueLabel(handler, flag1, flag2, data);
            }
            else if ((flag & VALUE_FORMULA_MASK) == VALUE_FORMULA_CODE) {
                if (mayBeDate) {
                    convertDateFormula(handler, flag1, flag2, data);
                }
                else {
                    convertValueFormula(handler, flag1, flag2, data);
                }
            }
            else {
                // Unrecognized value cell: keep the column in place.
                handler.emptyCell();
            }
        }
        else {
            // Label cells
            if ((flag1 & PROPAGATED_LABEL_MASK) == PROPAGATED_LABEL_CODE) {
                convertPropagatedLabelCell(handler, flag1, data);
            } else if ((flag1 & REGULAR_LABEL_MASK) == REGULAR_LABEL_CODE) {
                convertRegularLabelCell(handler, flag1, data);
            } else {
                // Unrecognized label cell: keep the column in place.
                handler.emptyCell();
            }
        }
    }

    public void convertValueConstant(EventHandler handler, int flag1, int flag2, DataBuffer data) {
        if ((flag1 & 0b01000000) != 0) {
            handler.emptyCell();
            return;
        }
        final String fmt = toValueFormat(flag1, flag2);
        double value = data.readSANEDouble();
        handler.numberCell(fmt, value);
    }

    public String toValueFormat(int flag1, int flag2) {
        final int decimalPlaces = flag2 & 0b111;
        return switch (flag1 & 0b00000111) {
            case 2 -> String.format("%%1.%df", decimalPlaces);
            case 3 -> String.format("$%%,1.%df", decimalPlaces);
            case 4 -> String.format("%%,1.%df", decimalPlaces);
            case 5 -> String.format("%%%%%%1.%df", decimalPlaces);
            default -> "%f";
        };
    }

    public void convertDateConstant(EventHandler handler, int flag1, int flag2, DataBuffer data) {
        if ((flag1 & 0b01000000) != 0) {
            handler.emptyCell();
            return;
        }
        final DateTimeFormatter fmt = toDateFormat(flag2);
        final double value = data.readSANEDouble();
        final LocalDate date = LocalDate.of(1904, 1, 1).plusDays((long)value);
        handler.dateCell(fmt, date);
    }

    public static final DateTimeFormatter STANDARD_DATE_FORMAT = DateTimeFormatter.ofPattern("MMMM dd yyyy");
    public static final DateTimeFormatter MON_DD_YYYY_FORMAT = DateTimeFormatter.ofPattern("MMM dd yyyy");
    public static final DateTimeFormatter DD_MON_YYYY_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy");
    public static final DateTimeFormatter MM_DD_YYYY_FORMAT = DateTimeFormatter.ofPattern("MM/dd/yyyy");
    public static final DateTimeFormatter MM_DD_YY_FORMAT = DateTimeFormatter.ofPattern("MM/dd/yy");
    public static final DateTimeFormatter DD_MM_YY_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yy");
    public static final DateTimeFormatter MONTH_DD_YYYY_FORMAT = DateTimeFormatter.ofPattern("MMMM dd yyyy");
    public static final DateTimeFormatter DD_MONTH_YYYY_FORMAT = DateTimeFormatter.ofPattern("dd MMMM yyyy");
    public DateTimeFormatter toDateFormat(int flag) {
        return switch (flag & 0b111) {
            case 1 -> MON_DD_YYYY_FORMAT;
            case 2 -> DD_MON_YYYY_FORMAT;
            case 3 -> MM_DD_YYYY_FORMAT;
            case 4 -> MM_DD_YY_FORMAT;
            case 5 -> DD_MM_YY_FORMAT;
            case 6 -> MONTH_DD_YYYY_FORMAT;
            case 7 -> DD_MONTH_YYYY_FORMAT;
            default -> STANDARD_DATE_FORMAT;
        };
    }

    public void convertValueLabel(EventHandler handler, int flag1, int flag2, DataBuffer data) {
        final Alignment alignment = toAlignment(flag1);
        // Ignoring @NA and @Error for now.
        final String string = data.readPascalString();
        final String expression = convertExpression(data);
        handler.stringFormulaCell(string, alignment, expression);
    }

    public Alignment toAlignment(int flag1) {
        return switch (flag1 & 0b111) {
            case 2 -> Alignment.LEFT;
            case 3 -> Alignment.RIGHT;
            case 4 -> Alignment.CENTER;
            default -> Alignment.DEFAULT;
        };
    }

    public void convertValueFormula(EventHandler handler, int flag1, int flag2, DataBuffer data) {
        final String fmt = toValueFormat(flag1, flag2);
        // Ignoring @NA and @Error for now.
        final double value = data.readSANEDouble();
        final String expression = convertExpression(data);
        handler.numberFormulaCell(fmt, value, expression);
    }

    public void convertDateFormula(EventHandler handler, int flag1, int flag2, DataBuffer data) {
        final DateTimeFormatter fmt = toDateFormat(flag2);
        final double value = data.readSANEDouble();
        final LocalDate date = LocalDate.of(1904, 1, 1).plusDays((long)value);
        final String expression = convertExpression(data);
        handler.dateFormulaCell(fmt, date, expression);
    }

    public String convertExpression(DataBuffer data) {
        StringBuilder sb = new StringBuilder();
        while (data.hasRemaining()) {
            int code = data.readUnsignedByte();
            sb.append(switch (code) {
                case 0xb6 -> "@Mid";
                case 0xb7 -> "@Find";
                case 0xb8 -> "@Join";
                case 0xb9 -> "@Val";
                case 0xba -> "@Upper";
                case 0xbb -> "@Lower";
                case 0xbc -> "@Len";
                case 0xbd -> "@Text";
                case 0xbe -> "@Date";
                case 0xbf -> "@Alert";
                case 0xc0 -> "@Deg";
                case 0xc1 -> "@Rad";
                case 0xc2 -> noArguments(data, "@Pi");
                case 0xc3 -> noArguments(data, "@True");
                case 0xc4 -> noArguments(data, "@False");
                case 0xc5 -> "@Not";
                case 0xc6 -> "@IsBlank";
                case 0xc7 -> "@IsNA";
                case 0xc8 -> "@IsError";
                case 0xc9 -> "@Exp";
                case 0xca -> "@Ln";
                case 0xcb -> "@Log";
                case 0xcc -> "@Cos";
                case 0xcd -> "@Sin";
                case 0xce -> "@Tan";
                case 0xcf -> "@ACos";
                case 0xd0 -> "@ASin";
                case 0xd1 -> "@ATan2";
                case 0xd2 -> "@ATan";
                case 0xd3 -> "@Mod";
                case 0xd4 -> "@FV";
                case 0xd5 -> "@PV";
                case 0xd6 -> "@PMT";
                case 0xd7 -> "@Term";
                case 0xd8 -> "@Rate";
                case 0xd9 -> "@Round";
                case 0xda -> "@Or";
                case 0xdb -> "@And";
                case 0xdc -> "@Sum";
                case 0xdd -> "@Avg";
                case 0xde -> "@Choose";
                case 0xdf -> "@Count";
                case 0xe0 -> {
                    // Followed by 3 bytes of zero
                    data.readBuffer(3);
                    yield "@Error";
                }
                case 0xe1 -> "@IRR";
                case 0xe2 -> "@If";
                case 0xe3 -> "@Int";
                case 0xe4 -> "@Lookup";
                case 0xe5 -> "@Max";
                case 0xe6 -> "@Min";
                case 0xe7 -> {
                    // Followed by 3 bytes of zero
                    data.readBuffer(3);
                    yield "@NA";
                }
                case 0xe8 -> "@NPV";
                case 0xe9 -> "@Sqrt";
                case 0xea -> "@Abs";
                case 0xec -> "<>";
                case 0xed -> ">=";
                case 0xee -> "<=";
                case 0xef -> "=";
                case 0xf0 -> ">";
                case 0xf1 -> "<";
                case 0xf2 -> ",";
                case 0xf3 -> "^";
                case 0xf4 -> ")";
                case 0xf5 -> "-";
                case 0xf6 -> "+";
                case 0xf7 -> "/";
                case 0xf8 -> "*";
                case 0xf9 -> "(";
                case 0xfa -> "-";
                case 0xfb -> "+";
                case 0xfc -> "...";
                case 0xfd -> NUMBER_FORMAT.format(data.readSANEDouble());
                case 0xfe -> {
                    int column = currentColumn + data.readSignedByte();
                    int row = currentRow + data.readSignedShort();
                    yield toCellReference(column, row);
                }
                case 0xff -> '"' + data.readPascalString() + '"';
                // These are unknown functions; useful to help identify what value goes with which function.
                default -> String.format("$%02x", code);
            });
        }
        return sb.toString();
    }

    /// A function without arguments is followed by three zero bytes, which are not part of
    /// the formula text.
    private static String noArguments(DataBuffer data, String name) {
        int at = data.position();
        if (data.remainingBytes() >= 3 && data.getUnsignedByte(at) == 0
                && data.getUnsignedByte(at + 1) == 0 && data.getUnsignedByte(at + 2) == 0) {
            data.readBuffer(3);
        }
        return name;
    }

    /// Build a cell reference from a zero-based column and a row number: column 0 is A,
    /// column 25 is Z and column 26 is AA.
    public String toCellReference(int column, int row) {
        int pos1 = column / 26;
        int pos2 = column % 26;
        StringBuilder buf = new StringBuilder();
        if (pos1 > 0) {
            buf.append((char)('A' + pos1 - 1));
        }
        buf.append((char)('A' + pos2));
        buf.append(row);
        return buf.toString();
    }

    public void convertPropagatedLabelCell(EventHandler handler, int flag1, DataBuffer data) {
        // Arbitrarily assuming cell is 10 characters wide
        int ch = data.readUnsignedByte();
        StringBuilder sb = new StringBuilder();
        for (int i=0; i<10; i++) {
            sb.append((char)ch);
        }
        handler.stringCell(sb.toString(), Alignment.CENTER);
    }

    public void convertRegularLabelCell(EventHandler handler, int flag1, DataBuffer data) {
        StringBuilder sb = new StringBuilder();
        final Alignment alignment = toAlignment(flag1);
        while (data.hasRemaining()) {
            sb.append((char)data.readUnsignedByte());
        }
        handler.stringCell(sb.toString(), alignment);
    }
}
