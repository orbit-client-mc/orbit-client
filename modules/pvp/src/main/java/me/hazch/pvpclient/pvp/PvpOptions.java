package me.hazch.pvpclient.pvp;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/** Options of the PvP module, stored under {@code "pvp"} in {@code pvpclient.json}. */
public final class PvpOptions {

	/**
	 * Vanilla blocks attacking for 10 ticks (0.5 s) after a click that hits nothing. When removed, every click
	 * swings again like 1.7. Enabled by default by product decision; some servers may treat it as an advantage.
	 */
	public static final Option.Bool REMOVE_HIT_DELAY = Option.bool("pvp", "removeHitDelay", true);

	public static final List<Option<?>> ALL = List.of(REMOVE_HIT_DELAY);

	private PvpOptions() {
	}
}
