package me.hazch.pvpclient.pvp;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/**
 * Options of the PvP module that both clients have, stored under {@code "pvp"} in {@code pvpclient.json}. Declared
 * once here so the keys, defaults and ranges are the same file on 1.8.9 and 26.3; an option only one client has
 * stays in that client, and each client registers these, its own and its HUD element's.
 */
public final class PvpOptions {

	/** Replaces the vanilla sensitivity slider with {@link #SENSITIVITY} and {@link #VERTICAL_SENSITIVITY}. */
	public static final Option.Bool PRECISE_SENSITIVITY = Option.bool("pvp", "preciseSensitivity", false);

	/** In the vanilla slider's percent (100 is the default 0.5). */
	public static final Option.IntRange SENSITIVITY = Option.intRange("pvp", "sensitivity", 1, 200, 100);

	/** Vertical speed relative to horizontal. */
	public static final Option.IntRange VERTICAL_SENSITIVITY = Option.intRange("pvp", "verticalSensitivity", 25, 200, 100);

	/**
	 * The movement card. On 1.8.9 it switches the sprint and sneak modes on; on 26.3 it only sprints all the time,
	 * since hold and toggle for sprint and sneak are the game's own there (Controls).
	 */
	public static final Option.Bool MOVEMENT_MODES = Option.bool("pvp", "movementModes", false);

	/** The "Velocidad de vuelo" card: flies at {@link #FLY_SPEED_PERCENT} in creative and spectator. */
	public static final Option.Bool FLY_SPEED = Option.bool("pvp", "flySpeed", false);

	/** Relative to the speed the game would fly at (100 leaves it as it is). */
	public static final Option.IntRange FLY_SPEED_PERCENT = Option.intRange("pvp", "flySpeedPercent", 25, 500, 200);

	/** The options above. */
	public static final List<Option<?>> ALL = List.of(PRECISE_SENSITIVITY, SENSITIVITY, VERTICAL_SENSITIVITY,
		MOVEMENT_MODES, FLY_SPEED, FLY_SPEED_PERCENT);

	private PvpOptions() {
	}
}
