package me.hazch.pvpclient.performance.texture;

import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.DirectColorModel;
import java.awt.image.IndexColorModel;
import java.awt.image.Raster;

/**
 * {@link BufferedImage#getRGB(int, int, int, int, int[], int, int)} with the same result, fast for the images PNG decoding
 * gives: 8-bit sRGB with or without alpha, palette, and packed int pixels. The JDK converts each pixel through the colour
 * model, a handful of virtual calls per pixel; a 256x resource pack has tens of millions of pixels, and that conversion was most
 * of a pack reload. Here the raster's samples are read in bulk and packed directly, which for these models is exactly what the
 * colour model returns. Anything else (grey, 16-bit, premultiplied, other colour spaces) goes through the JDK as before.
 */
public final class ImagePixels {

	private static final int OPAQUE = 0xFF000000;
	private static final int ARGB_RED = 0x00FF0000;
	private static final int ARGB_GREEN = 0x0000FF00;
	private static final int ARGB_BLUE = 0x000000FF;
	private static final int ARGB_ALPHA = 0xFF000000;
	private static final int BYTE_MASK = 0xFF;
	private static final int BITS_PER_COMPONENT = 8;

	private ImagePixels() {
	}

	/** Same contract as {@link BufferedImage#getRGB(int, int, int, int, int[], int, int)}. */
	public static int[] getRGB(BufferedImage image, int x, int y, int width, int height, int[] out, int offset, int scan) {
		int[] target = out != null ? out : new int[offset + height * scan];
		if (width <= 0 || height <= 0) {
			return target;
		}
		ColorModel model = image.getColorModel();
		Raster raster = image.getRaster();
		if (isPlainComponent(model, raster)) {
			readComponents(raster, model.hasAlpha(), x, y, width, height, target, offset, scan);
			return target;
		}
		if (model instanceof IndexColorModel palette && raster.getNumBands() == 1) {
			readPalette(raster, palette, x, y, width, height, target, offset, scan);
			return target;
		}
		if (isPackedArgb(model, raster)) {
			readPacked(raster, model.hasAlpha(), x, y, width, height, target, offset, scan);
			return target;
		}
		return image.getRGB(x, y, width, height, target, offset, scan);
	}

	/** 8 bits per component, sRGB, not premultiplied, one byte band per component: its samples are the ARGB values. */
	private static boolean isPlainComponent(ColorModel model, Raster raster) {
		if (!(model instanceof ComponentColorModel) || model.getTransferType() != DataBuffer.TYPE_BYTE
			|| model.isAlphaPremultiplied() || model.getColorSpace().getType() != ColorSpace.TYPE_RGB
			|| !model.getColorSpace().isCS_sRGB()) {
			return false;
		}
		int components = model.getNumComponents();
		if ((components != 3 && components != 4) || raster.getNumBands() != components
			|| raster.getNumDataElements() != components) {
			return false;
		}
		for (int size : model.getComponentSize()) {
			if (size != BITS_PER_COMPONENT) {
				return false;
			}
		}
		return true;
	}

	/** Packed int pixels with the standard ARGB (or RGB) masks, not premultiplied: the pixel is the ARGB value. */
	private static boolean isPackedArgb(ColorModel model, Raster raster) {
		if (!(model instanceof DirectColorModel direct) || model.getTransferType() != DataBuffer.TYPE_INT
			|| model.isAlphaPremultiplied() || !model.getColorSpace().isCS_sRGB() || raster.getNumDataElements() != 1) {
			return false;
		}
		return direct.getRedMask() == ARGB_RED && direct.getGreenMask() == ARGB_GREEN && direct.getBlueMask() == ARGB_BLUE
			&& (direct.hasAlpha() ? direct.getAlphaMask() == ARGB_ALPHA : direct.getAlphaMask() == 0);
	}

	private static void readComponents(Raster raster, boolean alpha, int x, int y, int width, int height, int[] out, int offset,
		int scan) {
		int bands = alpha ? 4 : 3;
		byte[] row = new byte[width * bands];
		for (int r = 0; r < height; r++) {
			raster.getDataElements(x, y + r, width, 1, row);
			int at = offset + r * scan;
			for (int c = 0, i = 0; c < width; c++, i += bands) {
				int a = alpha ? (row[i + 3] & BYTE_MASK) << 24 : OPAQUE;
				out[at + c] = a | (row[i] & BYTE_MASK) << 16 | (row[i + 1] & BYTE_MASK) << 8 | (row[i + 2] & BYTE_MASK);
			}
		}
	}

	private static void readPalette(Raster raster, IndexColorModel palette, int x, int y, int width, int height, int[] out,
		int offset, int scan) {
		int[] colors = new int[palette.getMapSize()];
		palette.getRGBs(colors);
		int[] row = new int[width];
		for (int r = 0; r < height; r++) {
			raster.getSamples(x, y + r, width, 1, 0, row);
			int at = offset + r * scan;
			for (int c = 0; c < width; c++) {
				int index = row[c];
				// An index past the map is left to the JDK, whatever it makes of it.
				out[at + c] = index < colors.length ? colors[index] : palette.getRGB(index);
			}
		}
	}

	private static void readPacked(Raster raster, boolean alpha, int x, int y, int width, int height, int[] out, int offset,
		int scan) {
		int[] row = new int[width];
		for (int r = 0; r < height; r++) {
			raster.getDataElements(x, y + r, width, 1, row);
			int at = offset + r * scan;
			if (alpha) {
				System.arraycopy(row, 0, out, at, width);
			} else {
				for (int c = 0; c < width; c++) {
					out[at + c] = row[c] | OPAQUE;
				}
			}
		}
	}
}
