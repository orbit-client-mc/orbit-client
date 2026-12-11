package me.hazch.pvpclient.font.download;

/**
 * A look at the first bytes of a font file. It says the data has the shape of a TrueType or OpenType font, nothing
 * about whether it is the font that was meant or a safe one.
 */
final class Sfnt {

	private static final int HEADER = 12;
	private static final int TABLE_ENTRY = 16;
	private static final int MAX_TABLES = 64;
	private static final int TRUETYPE = 0x00010000;
	private static final int TRUE = 0x74727565;
	private static final int OPEN_TYPE = 0x4F54544F;

	private Sfnt() {
	}

	static boolean looksValid(byte[] data) {
		if (data.length < HEADER) {
			return false;
		}
		int version = int32(data, 0);
		int tables = (data[4] & 0xFF) << 8 | data[5] & 0xFF;
		boolean knownVersion = version == TRUETYPE || version == TRUE || version == OPEN_TYPE;
		return knownVersion && tables > 0 && tables <= MAX_TABLES && HEADER + (long) tables * TABLE_ENTRY <= data.length;
	}

	private static int int32(byte[] data, int at) {
		return (data[at] & 0xFF) << 24 | (data[at + 1] & 0xFF) << 16 | (data[at + 2] & 0xFF) << 8 | data[at + 3] & 0xFF;
	}
}
