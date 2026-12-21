package me.hazch.pvpclient.font.download;

/**
 * A look at the first bytes of a font file. It says the data has the shape of a TrueType or OpenType font, nothing
 * about whether it is the font that was meant or a safe one.
 */
public final class Sfnt {

	private static final int HEADER = 12;
	private static final int TABLE_ENTRY = 16;
	private static final int MAX_TABLES = 64;
	private static final int TRUETYPE = 0x00010000;
	private static final int TRUE = 0x74727565;
	private static final int OPEN_TYPE = 0x4F54544F;
	/** The axes of a variable font, and the glyph variations of one with TrueType outlines. */
	private static final int FVAR = 0x66766172;
	private static final int GVAR = 0x67766172;

	private Sfnt() {
	}

	public static boolean looksValid(byte[] data) {
		if (data.length < HEADER) {
			return false;
		}
		int version = int32(data, 0);
		int tables = (data[4] & 0xFF) << 8 | data[5] & 0xFF;
		boolean knownVersion = version == TRUETYPE || version == TRUE || version == OPEN_TYPE;
		return knownVersion && tables > 0 && tables <= MAX_TABLES && HEADER + (long) tables * TABLE_ENTRY <= data.length;
	}

	/** Whether the outlines are TrueType ones; an OpenType font with PostScript (CFF) outlines says no. */
	public static boolean hasTrueTypeOutlines(byte[] data) {
		if (!looksValid(data)) {
			return false;
		}
		int version = int32(data, 0);
		return version == TRUETYPE || version == TRUE;
	}

	/**
	 * Whether it is a variable (multiple master) font, by the tables that make one. Those go through code paths of the
	 * font engine that static fonts never reach, so a downloaded one is not handed to it.
	 */
	public static boolean isVariable(byte[] data) {
		if (!looksValid(data)) {
			return false;
		}
		int tables = (data[4] & 0xFF) << 8 | data[5] & 0xFF;
		for (int i = 0; i < tables; i++) {
			int tag = int32(data, HEADER + i * TABLE_ENTRY);
			if (tag == FVAR || tag == GVAR) {
				return true;
			}
		}
		return false;
	}

	private static int int32(byte[] data, int at) {
		return (data[at] & 0xFF) << 24 | (data[at + 1] & 0xFF) << 16 | (data[at + 2] & 0xFF) << 8 | data[at + 3] & 0xFF;
	}
}
