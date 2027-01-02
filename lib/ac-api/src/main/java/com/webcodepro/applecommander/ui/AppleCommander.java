/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2002-2022 by Robert Greene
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
package com.webcodepro.applecommander.ui;

/**
 * Make AppleCommander version available.
 * <p>
 * Date created: Nov 16, 2002 9:13:25 PM
 * @author Rob Greene
 */
public class AppleCommander {
	public static final String VERSION;
	
	static {
		String version = AppleCommander.class.getPackage().getImplementationVersion();
		if (version == null) {
			// When run under the Java Module system (JPMS) we need to get it a different way.
			// On the class path (tests, or a jar without a manifest version) there is no
			// module descriptor at all.
			java.lang.module.ModuleDescriptor descriptor = AppleCommander.class.getModule().getDescriptor();
			version = descriptor == null ? "Development Build" : descriptor
				.version()
				.map(Object::toString)
				.orElse("Development Build");
		}
		VERSION = version;
	}
}
