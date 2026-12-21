package me.hazch.pvpclient.hud.element;

/** How lit one key is: fully while it is down, then fading out. */
public final class KeyFade {

	private boolean wasPressed;
	private long lastDown;

	/** From 0 (dark) to 1 (lit), given whether the key is down now. Called once per frame. */
	public float amount(boolean down, long now, int fadeMillis) {
		if (down) {
			wasPressed = true;
			lastDown = now;
			return 1.0F;
		}
		if (!wasPressed || fadeMillis <= 0) {
			return 0.0F;
		}
		return Math.max(0.0F, 1.0F - (now - lastDown) / (float) fadeMillis);
	}
}
