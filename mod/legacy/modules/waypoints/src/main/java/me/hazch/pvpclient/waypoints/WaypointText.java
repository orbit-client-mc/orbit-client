package me.hazch.pvpclient.waypoints;

/** Cleans names that are typed by the player or sent by a server before they are kept or drawn. */
public final class WaypointText {

	private static final char FORMAT_CODE = '§';

	private WaypointText() {
	}

	/**
	 * {@code raw} without colour codes or control characters, trimmed and at most {@code maxLength} characters.
	 * Empty when nothing readable is left.
	 */
	public static String clean(String raw, int maxLength) {
		if (raw == null) {
			return "";
		}
		StringBuilder kept = new StringBuilder();
		for (int i = 0; i < raw.length(); i++) {
			char chr = raw.charAt(i);
			if (chr == FORMAT_CODE) {
				i++;
			} else if (!Character.isISOControl(chr)) {
				kept.append(chr);
			}
		}
		String text = kept.toString().strip();
		if (text.length() <= maxLength) {
			return text;
		}
		int end = Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
		return text.substring(0, end).strip();
	}
}
