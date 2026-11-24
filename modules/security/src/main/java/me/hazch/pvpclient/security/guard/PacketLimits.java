package me.hazch.pvpclient.security.guard;

/**
 * Length prefixes read from packets are trusted by vanilla and used to pre-size collections, so a single
 * small packet can request gigabytes. A prefix is only valid if that many elements can still be read.
 */
public final class PacketLimits {

	private PacketLimits() {
	}

	public static boolean fits(int count, int minBytesPerElement, int readableBytes) {
		return count >= 0 && (long) count * minBytesPerElement <= readableBytes;
	}
}
