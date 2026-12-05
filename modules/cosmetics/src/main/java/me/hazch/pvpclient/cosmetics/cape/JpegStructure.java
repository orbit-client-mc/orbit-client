package me.hazch.pvpclient.cosmetics.cape;

import java.util.Arrays;

import me.hazch.pvpclient.cosmetics.CosmeticsTexts;

/**
 * A look through a JPG before ImageIO is given it. A progressive one is decoded over the whole picture once for each of
 * its scans, so a small file with thousands of them takes hours; and each of its parts costs memory to read. The same
 * walk takes the way up from the Exif part. Parts are told apart as the decoder does it.
 */
final class JpegStructure {

	/** Encoders write about ten scans. */
	static final int MAX_SCANS = 50;
	/** A photo has a few dozen parts, even with its profile and notes split among many. */
	static final int MAX_SEGMENTS = 1000;

	private static final int MARKER = 0xFF;
	private static final int EXIF = 0xE1;
	private static final int FIRST_RESTART = 0xD0;
	/** Also past the restarts: the mark that starts an image. */
	private static final int START_OF_IMAGE = 0xD8;
	private static final int END_OF_IMAGE = 0xD9;
	private static final int START_OF_SCAN = 0xDA;
	private static final int LENGTH_BYTES = 2;

	private JpegStructure() {
	}

	/**
	 * The orientation the file asks for, {@link ExifOrientation#UPRIGHT} when it does not say.
	 *
	 * @throws CapeRejectedException when it has more scans or parts than allowed
	 */
	static int orientationOf(byte[] jpeg) throws CapeRejectedException {
		int orientation = ExifOrientation.UPRIGHT;
		int segments = 0;
		int scans = 0;
		int at = LENGTH_BYTES;
		while (at + 1 < jpeg.length) {
			int marker = jpeg[at + 1] & 0xFF;
			if ((jpeg[at] & 0xFF) != MARKER || marker == MARKER) {
				// The coded picture, stray bytes or the padding before a mark.
				at++;
				continue;
			}
			if (marker == END_OF_IMAGE) {
				// What follows, such as the video of a moving photo, is not part of the picture.
				break;
			}
			if (hasNoLength(marker)) {
				at += LENGTH_BYTES;
				continue;
			}
			if (++segments > MAX_SEGMENTS) {
				throw new CapeRejectedException(CosmeticsTexts.JPEG_PARTS);
			}
			if (marker == START_OF_SCAN && ++scans > MAX_SCANS) {
				throw new CapeRejectedException(CosmeticsTexts.JPEG_SCANS);
			}
			int body = at + 2 * LENGTH_BYTES;
			if (body > jpeg.length) {
				break;
			}
			// The length counts its own two bytes; one that claims less still takes them up.
			int length = Math.max(LENGTH_BYTES, (jpeg[at + 2] & 0xFF) << 8 | jpeg[at + 3] & 0xFF);
			int next = at + LENGTH_BYTES + length;
			if (marker == EXIF && scans == 0 && orientation == ExifOrientation.UPRIGHT) {
				orientation = ExifOrientation.parse(Arrays.copyOfRange(jpeg, body, Math.min(next, jpeg.length)));
			}
			at = next;
		}
		return orientation;
	}

	/** Marks that stand alone: an escaped byte of the picture, the temporary mark, restarts and the start. */
	private static boolean hasNoLength(int marker) {
		return marker <= 1 || marker >= FIRST_RESTART && marker <= START_OF_IMAGE;
	}
}
