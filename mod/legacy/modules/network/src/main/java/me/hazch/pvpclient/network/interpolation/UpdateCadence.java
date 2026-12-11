package me.hazch.pvpclient.network.interpolation;

/**
 * How many ticks apart the server sends one entity's position. Hypixel updates players every tick, while
 * vanilla and Spigot track players every 2 ticks; interpolating over fewer ticks than that makes the player
 * move one tick and stand still the next. The estimate is the larger of the last two intervals, so an
 * alternating 1/2 cadence is treated as 2. Gaps longer than vanilla's 3 ticks (a player standing still, so the
 * server sends nothing) say nothing about the cadence and are ignored. One per remote player, game thread only.
 */
public final class UpdateCadence {

	static final int MAX_TICKS = InterpolationSteps.VANILLA;

	private int lastTick = Integer.MIN_VALUE;
	private int previousInterval = 1;
	private int lastInterval = 1;

	/** Records a position update at the entity's tick counter and returns the current cadence in ticks. */
	public int onUpdate(int entityTick) {
		if (lastTick != Integer.MIN_VALUE) {
			int interval = entityTick - lastTick;
			if (interval >= 1 && interval <= MAX_TICKS) {
				previousInterval = lastInterval;
				lastInterval = interval;
			}
		}
		lastTick = entityTick;
		return ticks();
	}

	public int ticks() {
		return Math.max(previousInterval, lastInterval);
	}
}
