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
package com.webcodepro.applecommander.ui.swt.util;

import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageDataProvider;
import org.eclipse.swt.widgets.Display;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Manage image for the SWT-base AppleCommander.
 * <p>
 * As of Dec 9 2003, the design has changed.  Instead of "programming" for
 * each image, there will be a series of public-scoped constants available
 * to retrieve an image.  This will make adding an image as simple as adding
 * the constant and adding that constant to the list of images to load, instead
 * of writing two methods, adding a private method, and adding code to the
 * constructor. 
 * <p>
 * Date created: Nov 17, 2002 6:53:08 PM
 * @author Rob Greene
 */
public class ImageManager {
	public static final String ICON_DISK = "diskicon.gif";
	public static final String ICON_STANDARD_FILE_VIEW = "standardfileview.gif";
	public static final String ICON_NATIVE_FILE_VIEW = "nativefileview.gif";
	public static final String ICON_DETAIL_FILE_VIEW = "detailfileview.gif";
	public static final String ICON_IMPORT_FILE = "importfile.gif";
	public static final String ICON_EXPORT_FILE = "exportfile.gif";
	public static final String ICON_SAVE_DISK_IMAGE = "saveimage.gif";
	public static final String ICON_DELETE_FILE = "deletefile.gif";
	public static final String ICON_SHOW_DELETED_FILES = "deletedfiles.gif";
	public static final String ICON_OPEN_DISK_IMAGE = "opendisk.gif";
	public static final String ICON_NEW_DISK_IMAGE = "newdisk.gif";
	public static final String ICON_ABOUT_APPLECOMMANDER = "about.gif";
	public static final String ICON_VIEW_FILE = "viewfile.gif";
	public static final String ICON_SAVE_DISK_IMAGE_AS = "saveas.gif";
	public static final String ICON_VIEW_AS_DATABASE = "database.gif";
	public static final String ICON_VIEW_IN_HEX = "hex.gif";
	public static final String ICON_VIEW_AS_IMAGE = "image.gif";
	public static final String ICON_PRINT_FILE = "print.gif";
	public static final String ICON_VIEW_IN_RAW_HEX = "raw.gif";
	public static final String ICON_VIEW_AS_SPREADSHEET = "spreadsheet.gif";
	public static final String ICON_VIEW_AS_TEXTFILE = "text.gif";
	public static final String ICON_VIEW_AS_WORDPROCESSOR = "wordprocessor.gif";
	public static final String ICON_VIEW_AS_BASIC_PROGRAM = "appleicon.gif";
	public static final String ICON_COPY = "copy.gif";
	public static final String ICON_COMPARE_DISKS = "comparedisks.gif";
	public static final String ICON_CHANGE_IMAGE_ORDER = "changeorder.gif";
	public static final String ICON_SHAPE_TABLE = "shape_table.gif";
	public static final String ICON_DISASSEMBLE_FILE = "disassemble.gif";
	public static final String ICON_SETTINGS = "settings.png";
	public static final String ICON_HEALTH_CHECK = "health-check.png";
	public static final String ICON_PLUS = "plus.png";
	public static final String ICON_MINUS = "minus.png";
	public static final String ICON_DISK_OPTIMIZE = "disk-optimize.png";

	public static final String LOGO_EXPORT_WIZARD        = "ExportWizardLogo.jpg";
	public static final String LOGO_APPLECOMMANDER       = "AppleCommanderLogo.jpg";
	public static final String LOGO_DISK_IMAGE_WIZARD    = "DiskImageWizardLogo.jpg";
	public static final String LOGO_IMPORT_WIZARD        = "ImportWizardLogo.jpg";
	public static final String LOGO_COMPARE_IMAGE_WIZARD = "CompareImageWizardLogo.jpg";
	
	private final Map<String,Image> images = new HashMap<>();
	static final String[] ICON_NAMES = {
		ICON_DISK,					ICON_STANDARD_FILE_VIEW,
		ICON_NATIVE_FILE_VIEW,		ICON_DETAIL_FILE_VIEW,
		ICON_IMPORT_FILE,			ICON_EXPORT_FILE,
		ICON_SAVE_DISK_IMAGE,		ICON_DELETE_FILE,
		ICON_SHOW_DELETED_FILES,	ICON_OPEN_DISK_IMAGE,
		ICON_NEW_DISK_IMAGE,		ICON_ABOUT_APPLECOMMANDER,
		ICON_DISASSEMBLE_FILE,		ICON_VIEW_FILE,
		ICON_SAVE_DISK_IMAGE_AS,	ICON_VIEW_AS_DATABASE,
		ICON_VIEW_IN_HEX,			ICON_VIEW_AS_IMAGE,
		ICON_PRINT_FILE,			ICON_VIEW_IN_RAW_HEX,
		ICON_VIEW_AS_SPREADSHEET,	ICON_VIEW_AS_TEXTFILE,
		ICON_VIEW_AS_WORDPROCESSOR,	ICON_VIEW_AS_BASIC_PROGRAM,
		ICON_COPY,					ICON_COMPARE_DISKS,
		ICON_CHANGE_IMAGE_ORDER,    ICON_SHAPE_TABLE,
		ICON_SETTINGS,				ICON_HEALTH_CHECK,
		ICON_PLUS,                  ICON_MINUS,
		ICON_DISK_OPTIMIZE
	};
	static final String[] LOGO_NAMES = {
		LOGO_EXPORT_WIZARD,			LOGO_APPLECOMMANDER,
		LOGO_DISK_IMAGE_WIZARD,		LOGO_IMPORT_WIZARD,
		LOGO_COMPARE_IMAGE_WIZARD
	};
	private static final String IMAGE_PATH = "/com/webcodepro/applecommander/ui/images/";
	private final String[] imageNames = Stream.concat(Stream.of(ICON_NAMES), Stream.of(LOGO_NAMES))
			.toArray(String[]::new);
	/**
	 * Construct the ImageManager and load all images.
	 */
	public ImageManager(Display display) {
        for (String imageName : imageNames) {
            Image image = createImage(display, imageName);
            images.put(imageName, image);
        }
	}
	/**
	 * Dispose of resources.
	 */
	public void dispose() {
        for (String imageName : imageNames) {
            Image image = images.get(imageName);
            image.dispose();
            images.remove(imageName);
        }
	}
	/**
	 * Creates an image.
	 */
	private Image createImage(Display display, String path) {
		ImageDataProvider provider = ScaledImageDataProvider.of(path);
		if (provider != null) {
			return new Image(display, provider);
		}
		try {
			InputStream stream = getClass().getResourceAsStream(IMAGE_PATH + path);
			if (stream != null) {
				Image image = new Image(display, stream);
				stream.close();
				return image;
			}
		} catch (Exception e) {
			// Ignored
		}
		return null;
	}
	/**
	 * Get an image.
	 */
	public Image get(String imageName) {
		return images.get(imageName);
	}
	/**
	 * The name of the double-size artwork for an image: "copy.gif" becomes
	 * "copy@2x.png". The double-size files are always PNG.
	 */
	static String doubleSizeName(String imageName) {
		int dot = imageName.lastIndexOf('.');
		String base = dot < 0 ? imageName : imageName.substring(0, dot);
		return base + "@2x.png";
	}
	/** Reads an image resource, or returns null if there is none. */
	static ImageData readImageData(String imageName) {
		try (InputStream stream = ImageManager.class.getResourceAsStream(IMAGE_PATH + imageName)) {
			return stream == null ? null : new ImageData(stream);
		} catch (IOException e) {
			return null;
		}
	}
	/**
	 * Supplies the original artwork at 100% zoom and the double-size artwork
	 * at 200% zoom, so icons stay sharp on high-resolution screens. For any
	 * other zoom it returns null and SWT scales the closest artwork it has.
	 */
	static class ScaledImageDataProvider implements ImageDataProvider {
		private final ImageData normal;
		private final ImageData doubled;

		ScaledImageDataProvider(ImageData normal, ImageData doubled) {
			this.normal = normal;
			this.doubled = doubled;
		}
		/** A provider for an image that has double-size artwork, or null. */
		static ScaledImageDataProvider of(String imageName) {
			ImageData normal = readImageData(imageName);
			ImageData doubled = readImageData(doubleSizeName(imageName));
			if (normal == null || doubled == null) {
				return null;
			}
			return new ScaledImageDataProvider(normal, doubled);
		}
		@Override
		public ImageData getImageData(int zoom) {
			return switch (zoom) {
				case 100 -> (ImageData) normal.clone();
				case 200 -> (ImageData) doubled.clone();
				default -> null;
			};
		}
	}
}
