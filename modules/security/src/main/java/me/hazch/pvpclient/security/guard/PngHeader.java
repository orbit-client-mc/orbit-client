package me.hazch.pvpclient.security.guard;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Reads image dimensions from a PNG header. Vanilla decodes a server's icon fully and only then checks that it
 * is 64x64, so a small compressed icon declaring huge dimensions can exhaust memory first.
 */
public final class PngHeader {

	/** 8-byte signature + IHDR chunk length and type + width + height. */
	public static final int HEADER_BYTES = 24;

	private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
	private static final byte[] IHDR = {'I', 'H', 'D', 'R'};

	private PngHeader() {
	}

	public static boolean hasSize(byte[] header, int width, int height) {
		if (header.length < HEADER_BYTES
			|| !Arrays.equals(header, 0, SIGNATURE.length, SIGNATURE, 0, SIGNATURE.length)
			|| !Arrays.equals(header, 12, 16, IHDR, 0, IHDR.length)) {
			return false;
		}
		ByteBuffer buffer = ByteBuffer.wrap(header);
		return buffer.getInt(16) == width && buffer.getInt(20) == height;
	}
}
