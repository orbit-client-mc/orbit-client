package me.hazch.pvpclient.visual.fog;

/**
 * Where the open-air fog starts and ends, from the player's percentages of the render distance. "No fog" pushes both
 * out of reach. No game classes, so both clients use it and it is testable without the game.
 */
public final class FogDistances {

	/** Far beyond any render distance, so the fog factor stays at zero. */
	public static final float FAR = 1.0E6F;
	/** Fog must end after it starts, or the linear fog factor divides by zero. */
	private static final float MIN_LENGTH = 1.0F;
	private static final float PERCENT = 100.0F;

	private FogDistances() {
	}

	/** Distance at which the fog starts. */
	public static float start(float renderDistance, boolean none, int startPercent) {
		return none ? FAR : renderDistance * startPercent / PERCENT;
	}

	/** Distance at which the fog is total; always past {@link #start}. */
	public static float end(float renderDistance, boolean none, int startPercent, int endPercent) {
		if (none) {
			return FAR * 2;
		}
		return Math.max(start(renderDistance, false, startPercent) + MIN_LENGTH, renderDistance * endPercent / PERCENT);
	}
}
