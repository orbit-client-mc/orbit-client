package me.hazch.pvpclient.waypoints;

/** A one-line name being typed. */
public record TextEntry(String text, int maxLength) {

	public static TextEntry of(String text, int maxLength) {
		return new TextEntry(text, maxLength);
	}

	public TextEntry type(char chr) {
		boolean isText = chr >= ' ' && !Character.isISOControl(chr) && chr != '§';
		return isText && text.length() < maxLength ? new TextEntry(text + chr, maxLength) : this;
	}

	public TextEntry erase() {
		if (text.isEmpty()) {
			return this;
		}
		return new TextEntry(text.substring(0, text.offsetByCodePoints(text.length(), -1)), maxLength);
	}
}
