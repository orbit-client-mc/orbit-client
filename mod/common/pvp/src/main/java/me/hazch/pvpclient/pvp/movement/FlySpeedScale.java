package me.hazch.pvpclient.pvp.movement;

/**
 * The flight speed the "Velocidad de vuelo" card gives, from the one the player's abilities hold. Each client reads
 * the game mode and the options and calls {@link #scaled}; the abilities themselves are never written.
 */
public final class FlySpeedScale {

	/**
	 * A boost never goes past this (8 times vanilla): sprint-flying much faster moves more blocks in a tick than
	 * a vanilla server accepts, and it pulls the player back.
	 */
	public static final float MAX_BOOSTED = 0.4F;

	private static final float PERCENT = 100.0F;

	private FlySpeedScale() {
	}

	/** The speed to fly at: {@code base} unless the card is on and the player is in creative or spectator. */
	public static float scaled(float base, boolean enabled, boolean creativeOrSpectator, int percent) {
		if (!enabled || !creativeOrSpectator) {
			return base;
		}
		// A base already over the limit (a server's own fly speed) is kept, not cut down.
		return Math.min(base * (percent / PERCENT), Math.max(base, MAX_BOOSTED));
	}
}
