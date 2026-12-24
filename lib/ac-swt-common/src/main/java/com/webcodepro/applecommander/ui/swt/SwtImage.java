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
package com.webcodepro.applecommander.ui.swt;

import com.webcodepro.applecommander.storage.filters.imagehandlers.AppleImage;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.graphics.RGB;

import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * SwtImage is a specific implementation of AppleImage that handles all
 * SWT related coding surrounding image manipulation.
 * <p>
 * Date Created: Mar 25, 2003
 * @author Rob Greene
 */
public class SwtImage extends AppleImage {
	private final ImageData imageData;
	/**
	 * Create SwtImage.  Verifies all (known) required classes are available
	 * as well as sets up the class.
	 */
	public SwtImage(int width, int height) throws ClassNotFoundException {
		super(new String[] { "BMP", "RLE", "JPEG", "ICO" });
		Class.forName("org.eclipse.swt.graphics.ImageLoader");
		Class.forName("org.eclipse.swt.graphics.ImageData");
		Class.forName("org.eclipse.swt.graphics.Image");
		Class.forName("org.eclipse.swt.SWT");
		// Gives better results than manually building the ImageData
		// object.  However, explicitly requires DLL in the path.
		imageData = new Image(null, width, height).getImageData();
	}
	/**
	 * Set a color point.
	 */
	public void setPoint(int x, int y, int color) {
		imageData.setPixel(x, y, color);
	}
	/**
	 * Get a color point.
	 */
	public int getPoint(int x, int y) {
		return imageData.getPixel(x,y);
	}
	/**
	 * Save the image.
	 */
	public void save(OutputStream outputStream) {
		ImageLoader imageLoader = new ImageLoader();
		int format = switch (getFileExtension()) {
			case "BMP" -> SWT.IMAGE_BMP;
			case "RLE" -> SWT.IMAGE_BMP_RLE;
			case "GIF" -> SWT.IMAGE_GIF;
			case "ICO" -> SWT.IMAGE_ICO;
			case "JPEG" -> SWT.IMAGE_JPEG;
			default -> SWT.IMAGE_PNG;
		};
		// SWT's GIF writer accepts only indexed images of depth 1, 4 or 8;
		// the image built in the constructor uses direct (24- or 32-bit) color.
		ImageData data = format == SWT.IMAGE_GIF ? toIndexed(imageData) : imageData;
		imageLoader.data = new ImageData[] { data };
		imageLoader.save(outputStream, format);
	}
	/**
	 * Return an 8-bit indexed copy of the image, as GIF requires.  When the
	 * image has at most 256 distinct colors (every Apple II mode except
	 * some IIGS pictures), the palette holds exactly those colors and the
	 * copy is lossless.  Otherwise each pixel is mapped to the nearest color
	 * of a fixed 256-color palette (8 levels of red and green, 4 of blue).
	 * An image that is already indexed is returned unchanged.
	 */
	static ImageData toIndexed(ImageData source) {
		if (!source.palette.isDirect && source.depth <= 8) {
			return source;
		}
		Map<Integer,Integer> indexes = new LinkedHashMap<>();
		for (int y = 0; y < source.height && indexes.size() <= 256; y++) {
			for (int x = 0; x < source.width && indexes.size() <= 256; x++) {
				indexes.putIfAbsent(rgbAt(source, x, y), indexes.size());
			}
		}
		boolean exact = indexes.size() <= 256;
		RGB[] colors = new RGB[256];
		if (exact) {
			for (int i = 0; i < colors.length; i++) {
				colors[i] = new RGB(0, 0, 0);
			}
			indexes.forEach((rgb, index) -> colors[index] = toRGB(rgb));
		} else {
			for (int i = 0; i < colors.length; i++) {
				colors[i] = new RGB(((i >> 5) & 7) * 255 / 7, ((i >> 2) & 7) * 255 / 7, (i & 3) * 255 / 3);
			}
		}
		ImageData target = new ImageData(source.width, source.height, 8, new PaletteData(colors));
		for (int y = 0; y < source.height; y++) {
			for (int x = 0; x < source.width; x++) {
				int rgb = rgbAt(source, x, y);
				int index = exact ? indexes.get(rgb)
						: ((((rgb >> 16) & 0xff) * 7 + 127) / 255 << 5)
						| ((((rgb >> 8) & 0xff) * 7 + 127) / 255 << 2)
						| (((rgb & 0xff) * 3 + 127) / 255);
				target.setPixel(x, y, index);
			}
		}
		return target;
	}
	private static int rgbAt(ImageData source, int x, int y) {
		RGB rgb = source.palette.getRGB(source.getPixel(x, y));
		return (rgb.red << 16) | (rgb.green << 8) | rgb.blue;
	}
	private static RGB toRGB(int rgb) {
		return new RGB((rgb >> 16) & 0xff, (rgb >> 8) & 0xff, rgb & 0xff);
	}
	/**
	 * Return the width of the image.
	 */
	public int getWidth() {
		return imageData.width;
	}
	/**
	 * Return the height of the image.
	 */
	public int getHeight() {
		return imageData.height;
	}
}
