package me.hazch.pvpclient.network.interpolation;

/**
 * How many ticks a remote player takes to reach each position the server sends. Vanilla always uses 3, which
 * keeps a player moving at constant speed about 3 ticks (150 ms) behind the last known position. Fewer steps
 * follow the server closer but show uneven arrivals as stutter, so the count follows the measured jitter:
 * with steady packets 1 tick, with some jitter 2, otherwise (or before any measurement) vanilla's 3. It never
 * goes below how often the server sends that entity's position ({@link UpdateCadence}), or the entity would
 * move one tick and pause the next.
 */
public final class InterpolationSteps {

	public static final int VANILLA = 3;
	static final double STEADY_JITTER_MILLIS = 4.0;
	static final double MODERATE_JITTER_MILLIS = 12.0;

	private InterpolationSteps() {
	}

	public static int of(double jitterMillis, int updateIntervalTicks) {
		int steps = Math.max(forJitter(jitterMillis), updateIntervalTicks);
		return Math.min(steps, VANILLA);
	}

	public static int forJitter(double jitterMillis) {
		if (Double.isNaN(jitterMillis)) {
			return VANILLA;
		}
		if (jitterMillis < STEADY_JITTER_MILLIS) {
			return 1;
		}
		if (jitterMillis < MODERATE_JITTER_MILLIS) {
			return 2;
		}
		return VANILLA;
	}
}
