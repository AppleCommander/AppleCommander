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

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/// A generic database converter.
public interface DatabaseConverter {
    /// Convert the document using the given event handler callback.
    void convert(EventHandler handler);

    /// The event handler is the callback mechanism for exporting the data.
    interface EventHandler {
        /// Indicates the name (and version, if applicable) of the source application.
        void name(String name);

        /// Column headers for each column.
        void headers(List<ColumnHeader> headers);

        /// Initiate a new row.
        RowHandler newRow();
    }

    /// Column header definition. The assumption is that a database has a uniform alignment
    /// for the entire column.
    record ColumnHeader(String text, Alignment alignment) {}

    /// The `RowHandler` is used to build out the contents of a row.
    interface RowHandler {
        /// Add an empty value.
        void emptyValue();

        /// Add a value with a string value.
        void stringValue(String string);

        /// Add an integer value with format string.
        void integerValue(String fmt, int value);

        /// Add a date value.
        void dateValue(DateTimeFormatter formatter, LocalDate date);

        /// Add a time value.
        void timeValue(DateTimeFormatter formatter, LocalTime time);
    }
}
