package me.hazch.pvpclient.hud.fps;

/**
 * Text of the FPS counter. The game updates its FPS once per second but the HUD draws every frame, so the
 * string is only rebuilt when the number changes: no per-frame allocation.
 */
public final class FpsLabel {

	private int shown = Integer.MIN_VALUE;
	private String text = "";

	public String text(int fps) {
		int value = Math.max(0, fps);
		if (value != shown) {
			shown = value;
			text = value + " FPS";
		}
		return text;
	}
}
