package org.applecommander.converter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/// A generic spreadsheet converter.
public interface SpreadsheetConverter {
    /// Convert the document using the given event handler callback.
    void convert(EventHandler handler);

    /// The event handler is the callback mechanism for rendering the spreadsheet.
    interface EventHandler {
        /// Indicates the name (and version, if applicable) of the source application.
        void name(String name);

        /// Set the current row number. If the row exists, the cells will be added. If the row does not exist,
        /// this is a new row.  If there is a large gap in rows, all those blank rows should be created.
        void setRowNumber(int rowNumber);

        /// Add an empty cell.
        void emptyCell();

        /// Add a cell with a number constant. `fmt` is the format string determined by the converter.
        void numberCell(String fmt, double value);

        /// Add a cell with a number function and its current value.
        void numberFormulaCell(String fmt, double value, String expression);

        /// Add a cell with a string value.
        void stringCell(String string, Alignment alignment);

        /// Add a cell with a string function and its current value.
        void stringFormulaCell(String string, Alignment alignment, String expression);

        /// Add a cell with a date value.
        void dateCell(DateTimeFormatter formatter, LocalDate date);

        /// Add a cell with a date function and its current value.
        void dateFormulaCell(DateTimeFormatter formatter, LocalDate date, String expression);
    }

    /// Cell alignment values.
    enum Alignment {
        DEFAULT, LEFT, RIGHT, CENTER;
    }
}
