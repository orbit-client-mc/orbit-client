package me.hazch.pvpclient.font.download;

/** A file with the shape of the smallest font, for tests. */
public final class SfntFile {

	private SfntFile() {
	}

	/** A TrueType header with one table entry. */
	public static byte[] bytes() {
		byte[] data = new byte[12 + 16];
		data[1] = 1;
		data[5] = 1;
		return data;
	}
}
