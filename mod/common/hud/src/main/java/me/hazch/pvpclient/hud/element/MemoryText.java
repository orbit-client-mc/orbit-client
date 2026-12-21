package me.hazch.pvpclient.hud.element;

/** How the memory element writes the Java heap. */
public final class MemoryText {

	public enum Format {
		AMOUNT,
		PERCENT
	}

	private static final long MEBIBYTE = 1024L * 1024L;
	private static final int PERCENT_SCALE = 100;

	private MemoryText() {
	}

	public static String of(long usedBytes, long maxBytes, Format format) {
		return switch (format) {
			case AMOUNT -> "RAM " + usedBytes / MEBIBYTE + "/" + maxBytes / MEBIBYTE + " MB";
			case PERCENT -> "RAM " + (maxBytes > 0 ? usedBytes * PERCENT_SCALE / maxBytes : 0) + " %";
		};
	}
}
