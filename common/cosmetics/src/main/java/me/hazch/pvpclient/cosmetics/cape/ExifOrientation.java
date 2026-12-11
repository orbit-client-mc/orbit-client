package me.hazch.pvpclient.cosmetics.cape;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Which way up a JPG is meant to be seen. Cameras and phones often store a photo lying down and say so in its Exif
 * data, which ImageIO ignores. The numbers are the tag's own: 1 is already upright, 5 to 8 swap width and height.
 */
final class ExifOrientation {

	static final int UPRIGHT = 1;
	private static final int LAST = 8;
	/** The first of those that turn the picture a quarter. */
	private static final int FIRST_QUARTER_TURN = 5;
	private static final byte[] EXIF_HEADER = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
	private static final int ORIENTATION_TAG = 0x0112;
	private static final int TIFF_HEADER_BYTES = 8;
	private static final int ENTRY_BYTES = 12;
	/** Where an entry's value starts, after its tag, type and count. */
	private static final int VALUE_AT = 8;

	private ExifOrientation() {
	}

	static boolean swapsSides(int orientation) {
		return orientation >= FIRST_QUARTER_TURN;
	}

	/** Reads the tag from the data of an Exif segment. Every position in it comes from the file: all are checked. */
	static int parse(byte[] segment) {
		int start = EXIF_HEADER.length;
		if (segment.length < start + TIFF_HEADER_BYTES
				|| !Arrays.equals(segment, 0, start, EXIF_HEADER, 0, start)) {
			return UPRIGHT;
		}
		ByteBuffer tiff = ByteBuffer.wrap(segment, start, segment.length - start).slice();
		if (tiff.get(0) == 'I' && tiff.get(1) == 'I') {
			tiff.order(ByteOrder.LITTLE_ENDIAN);
		} else if (tiff.get(0) != 'M' || tiff.get(1) != 'M') {
			return UPRIGHT;
		}
		int directory = tiff.getInt(4);
		if (directory < TIFF_HEADER_BYTES || directory > tiff.limit() - 2) {
			return UPRIGHT;
		}
		int entries = Short.toUnsignedInt(tiff.getShort(directory));
		for (int i = 0; i < entries; i++) {
			int entry = directory + 2 + i * ENTRY_BYTES;
			if (entry > tiff.limit() - ENTRY_BYTES) {
				break;
			}
			if (Short.toUnsignedInt(tiff.getShort(entry)) == ORIENTATION_TAG) {
				int value = Short.toUnsignedInt(tiff.getShort(entry + VALUE_AT));
				return value >= UPRIGHT && value <= LAST ? value : UPRIGHT;
			}
		}
		return UPRIGHT;
	}

	/**
	 * Where a rectangle of the picture as it is seen lies in the picture as it is stored.
	 *
	 * @param width  of the stored picture
	 * @param height of the stored picture
	 */
	static Rectangle stored(Rectangle seen, int orientation, int width, int height) {
		if (orientation == UPRIGHT) {
			return seen;
		}
		try {
			Rectangle2D back = turn(orientation, width, height).createInverse()
				.createTransformedShape(seen).getBounds2D();
			return new Rectangle((int) Math.round(back.getX()), (int) Math.round(back.getY()),
				(int) Math.round(back.getWidth()), (int) Math.round(back.getHeight()));
		} catch (NoninvertibleTransformException e) {
			throw new IllegalStateException("A turn can always be undone", e);
		}
	}

	/** Where a stored point (x, y) is shown, as AffineTransform takes it: m00, m10, m01, m11, m02, m12. */
	private static AffineTransform turn(int orientation, int width, int height) {
		return switch (orientation) {
			case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
			case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
			case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
			case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
			case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
			case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
			case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
			default -> throw new IllegalArgumentException("Not an Exif orientation: " + orientation);
		};
	}

	/** The stored picture turned and mirrored as {@code orientation} says. */
	static BufferedImage apply(BufferedImage stored, int orientation) {
		if (orientation == UPRIGHT) {
			return stored;
		}
		int width = stored.getWidth();
		int height = stored.getHeight();
		AffineTransform turn = turn(orientation, width, height);
		boolean swapped = swapsSides(orientation);
		BufferedImage shown = new BufferedImage(swapped ? height : width, swapped ? width : height,
			BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = shown.createGraphics();
		graphics.drawImage(stored, turn, null);
		graphics.dispose();
		return shown;
	}
}
