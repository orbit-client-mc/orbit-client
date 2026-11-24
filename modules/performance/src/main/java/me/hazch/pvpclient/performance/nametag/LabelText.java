package me.hazch.pvpclient.performance.nametag;

/** Which label strings the batch can draw exactly like vanilla. */
final class LabelText {

	private static final char FORMAT = '§';

	private LabelText() {
	}

	/**
	 * Underline and strikethrough are drawn by the text renderer as separate lines straight to the screen, not as
	 * glyphs, so labels using them keep the vanilla path.
	 */
	static boolean canBatch(String text) {
		for (int i = text.indexOf(FORMAT); i >= 0 && i + 1 < text.length(); i = text.indexOf(FORMAT, i + 1)) {
			char code = Character.toLowerCase(text.charAt(i + 1));
			if (code == 'm' || code == 'n') {
				return false;
			}
		}
		return true;
	}
}
