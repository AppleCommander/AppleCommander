package org.applecommander.converter;

import org.applecommander.util.DataBuffer;
import org.applecommander.util.HexDumpUtil;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppleWorksSpreadsheetConverterTest {
    @Test
    public void test() {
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
        AppleWorksSpreadsheetConverter converter = new AppleWorksSpreadsheetConverter(DataBuffer.wrap(data));

        SpreadsheetCaptureHandler handler = new  SpreadsheetCaptureHandler();
        handler.setRowNumber(1);
        handler.emptyCells(7);
        handler.stringCell("A", SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("Roenick, Jeremy", SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("(JEMs,SpellCopy)", SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("Biology", SpreadsheetConverter.Alignment.DEFAULT);
        handler.setRowNumber(3);
        handler.stringCell("ID",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("Student",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("Grade",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.setRowNumber(4);
        handler.stringCell("RW1",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("Williams, Reggie",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("B",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.setRowNumber(5);
        handler.stringCell("DM1",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("Mutombo, Dikembe",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("C+",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.setRowNumber(6);
        handler.stringCell("LE1",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("Ellis, LaPhonso",  SpreadsheetConverter.Alignment.DEFAULT);
        handler.stringCell("C",  SpreadsheetConverter.Alignment.DEFAULT);
        final List<Row> expected = Collections.unmodifiableList(handler.getRows());

        handler.reset();
        converter.convert(handler);
        assertEquals(expected, handler.getRows());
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
    public record StringCell(String string, SpreadsheetConverter.Alignment alignment) implements Cell {}
    /// Represents a string formula cell.
    public record StringFormulaCell(String string, SpreadsheetConverter.Alignment alignment, String expression) implements Cell {}

    /// Capture the spreadsheet.
    public static final class SpreadsheetCaptureHandler implements SpreadsheetConverter.EventHandler {
        private final List<Row> rows = new ArrayList<>();
        private Row currentRow;

        /// Get the resulting spreadsheet data.
        public List<Row> getRows() {
            return rows;
        }

        /// Reset the capture components.
        public void reset() {
            this.currentRow = null;
            this.rows.clear();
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
        public void stringFormulaCell(String string, SpreadsheetConverter.Alignment alignment, String expression) {
            this.currentRow.cells.add(new StringFormulaCell(string, alignment, expression));
        }

        /// Add a cell with a number function and its current value.
        @Override
        public void numberFormulaCell(String fmt, double value, String expression) {
            this.currentRow.cells.add(new NumberFormulaCell(fmt, value, expression));
        }

        /// Add a cell with a string value.
        @Override
        public void stringCell(String string, SpreadsheetConverter.Alignment alignment) {
            this.currentRow.cells.add(new StringCell(string, alignment));
        }
    }
}
