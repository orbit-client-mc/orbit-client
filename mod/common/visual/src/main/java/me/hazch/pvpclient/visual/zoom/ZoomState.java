package me.hazch.pvpclient.visual.zoom;

/**
 * How far the camera is zoomed in, as a magnification ({@code 1} is no zoom). While the key is held the
 * magnification eases towards the target (or jumps there without animation); the wheel multiplies the target.
 * Time is passed in, so the maths is testable without the game.
 */
public final class ZoomState {

	/** Fraction of the remaining distance left after one second: the ease takes about a quarter of a second. */
	private static final double EASE_PER_SECOND = 1.0E-5;
	private static final double NANOS_PER_SECOND = 1.0E9;
	/** Longest frame taken into account, so a hitch does not snap the zoom. */
	private static final long MAX_FRAME_NANOS = 100_000_000L;
	/** Close enough to stop animating. */
	private static final float SETTLED = 0.002F;
	/** Each wheel notch zooms in or out by this factor. */
	private static final float SCROLL_STEP = 1.15F;

	static final float MIN_FACTOR = 1.5F;
	static final float MAX_FACTOR = 50.0F;

	private float magnification = 1.0F;
	private float target = 1.0F;
	private boolean held;
	private long lastNanos = -1;

	/** Advances the animation; {@code factor} is the configured zoom used when the key is first pressed. */
	public void update(boolean keyHeld, int factor, boolean smooth, long nowNanos) {
		if (keyHeld && !held) {
			target = clampFactor(factor);
		}
		held = keyHeld;
		float goal = held ? target : 1.0F;
		long elapsed = lastNanos < 0 ? 0 : Math.min(MAX_FRAME_NANOS, Math.max(0, nowNanos - lastNanos));
		lastNanos = nowNanos;
		if (!smooth) {
			magnification = goal;
			return;
		}
		double remaining = Math.pow(EASE_PER_SECOND, elapsed / NANOS_PER_SECOND);
		magnification = (float) (goal + (magnification - goal) * remaining);
		if (Math.abs(magnification - goal) < SETTLED) {
			magnification = goal;
		}
	}

	/** One wheel movement while zoomed: positive zooms in. */
	public void scroll(int notches) {
		if (held && notches != 0) {
			target = clampFactor(target * (float) Math.pow(SCROLL_STEP, notches));
		}
	}

	public boolean held() {
		return held;
	}

	/** True while zoomed in or still animating back out. */
	public boolean active() {
		return held || magnification > 1.0F;
	}

	/** Multiplier for the field of view. */
	public float fovMultiplier() {
		return 1.0F / magnification;
	}

	public float magnification() {
		return magnification;
	}

	private static float clampFactor(float factor) {
		return Math.max(MIN_FACTOR, Math.min(MAX_FACTOR, factor));
	}
}
