package me.hazch.pvpclient.visual.view;

/**
 * How high the fire overlay reaches on screen. Both games draw it {@link #VANILLA_OFFSET} below the centre; lower
 * levels sink it further. No game classes, so both clients use it and it is testable without the game.
 */
public final class FireLevel {

	/** The vertical offset both games give the fire overlay. */
	public static final float VANILLA_OFFSET = -0.3F;
	/** How much further down the overlay sinks at level 0. */
	private static final float SINK = 0.7F;
	private static final float PERCENT = 100.0F;

	private FireLevel() {
	}

	/** Vertical offset of the overlay: vanilla's at level 100, sunk further down at lower levels. */
	public static float offset(int levelPercent) {
		return VANILLA_OFFSET - (1.0F - levelPercent / PERCENT) * SINK;
	}
}
