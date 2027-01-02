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

import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import org.applecommander.resource.ResourceForkListing;
import org.applecommander.resource.ResourceForkListing.Entry;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * List the resources in the resource fork of a GS/OS extended file (ProDOS
 * storage type $5) as UTF-8 text: for each resource its type (with the name
 * of known types such as rIcon, rPString, rVersion and rComment), ID, offset,
 * size and attributes, followed by the decoded content of simple types
 * (version, comment and text resources, Pascal, C and GS/OS strings, string
 * lists). A damaged fork is listed as far as it can be read, with the
 * problems at the end. A file with no resource fork gets a one-line note.
 * See {@link ResourceForkListing}.
 */
public class ResourceForkFileFilter implements FileFilter {
	public byte[] filter(FileEntry fileEntry) {
		ByteArrayOutputStream byteArray = new ByteArrayOutputStream();
		PrintWriter out = new PrintWriter(new OutputStreamWriter(byteArray, StandardCharsets.UTF_8));
		byte[] fork = null;
		String unreadable = null;
		if (fileEntry instanceof ProdosFileEntry prodos && prodos.isExtendedFile()) {
			try {
				fork = prodos.getResourceForkData();
			} catch (RuntimeException ex) {
				unreadable = ex.getMessage();
			}
		}
		String name = fileEntry.getFilename();
		if (unreadable != null) {
			out.printf("The resource fork of %s could not be read: %s%n", name, unreadable);
		} else if (fork == null) {
			out.printf("%s has no resource fork.%n", name);
		} else {
			print(out, name, ResourceForkListing.read(fork));
		}
		out.flush();
		return byteArray.toByteArray();
	}

	/** Print a listing. */
	public static void print(PrintWriter out, String name, ResourceForkListing listing) {
		out.printf("Resource fork of %s: %,d bytes", name, listing.forkSize());
		if (listing.indexSlots() >= 0) {
			out.printf(", %d resource%s (index of %d slots, %d used)", listing.entries().size(),
					listing.entries().size() == 1 ? "" : "s", listing.indexSlots(), listing.indexUsed());
		}
		out.println();
		if (!listing.entries().isEmpty()) {
			out.println();
			out.printf("%-5s  %-18s  %-9s  %-9s  %8s  %s%n", "Type", "Name", "ID", "Offset", "Size", "Attr");
			for (Entry entry : listing.entries()) {
				out.printf("$%04X  %-18s  $%08X  $%07X  %,8d  $%04X%n", entry.type(), entry.name(), entry.id(),
						entry.offset(), entry.size(), entry.attributes());
				List<String> lines = listing.describe(entry);
				for (String line : lines) {
					out.printf("       %s%n", line);
				}
			}
		}
		if (!listing.problems().isEmpty()) {
			out.println();
			out.println("Problems:");
			for (String problem : listing.problems()) {
				out.printf("  %s%n", problem);
			}
		}
	}

	public String getSuggestedFileName(FileEntry fileEntry) {
		return fileEntry.getFilename().trim() + ".resources.txt"; //$NON-NLS-1$
	}
}