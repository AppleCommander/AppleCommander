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
        void headers(List<String> headers);

        /// Row of data.
        void row(List<Data> values);
    }

    /// Possible data types recognized.
    enum Type {
        EMPTY, STRING, DATE, TIME
    }

    /// A single value for a column in a row.
    record Data(Type type, Object value, String text) {
        public static final Data EMPTY = new Data(Type.EMPTY, "-", "-");
    }
}
