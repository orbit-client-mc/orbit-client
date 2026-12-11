package me.hazch.pvpclient.hud.fps;

/**
 * Text of the FPS counter. The game updates its FPS once per second but the HUD draws every frame, so the
 * string is only rebuilt when the number or the format changes: no per-frame allocation.
 */
public final class FpsLabel {

	/** How the number is written. */
	public enum Format {
		SUFFIX,
		PREFIX,
		NUMBER
	}

	private int shown = Integer.MIN_VALUE;
	private Format shownFormat;
	private String text = "";

	public String text(int fps) {
		return text(fps, Format.SUFFIX);
	}

	public String text(int fps, Format format) {
		int value = Math.max(0, fps);
		if (value != shown || format != shownFormat) {
			shown = value;
			shownFormat = format;
			text = switch (format) {
				case SUFFIX -> value + " FPS";
				case PREFIX -> "FPS: " + value;
				case NUMBER -> String.valueOf(value);
			};
		}
		return text;
	}
}
