package me.hazch.pvpclient.pvp;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.pvp.movement.MovementStatusElement;
import me.hazch.pvpclient.pvp.movement.SneakMode;
import me.hazch.pvpclient.pvp.movement.SprintMode;
import me.hazch.pvpclient.pvp.movement.ToggleMovement;

/** Options of the PvP module, stored under {@code "pvp"} in {@code pvpclient.json}. */
public final class PvpOptions {

	/**
	 * Vanilla blocks attacking for 10 ticks (0.5 s) after a click that hits nothing. When removed, every click
	 * swings again like 1.7. Enabled by default by product decision; some servers may treat it as an advantage.
	 */
	public static final Option.Bool REMOVE_HIT_DELAY = Option.bool("pvp", "removeHitDelay", true);

	/** Mouse motion straight from the device, without the system's pointer speed and acceleration. */
	public static final Option.Bool RAW_INPUT = Option.bool("pvp", "rawInput", true);

	/** Reads mouse and keyboard again right before the ticks run and right before the camera turns. */
	public static final Option.Bool FRESH_INPUT = Option.bool("pvp", "freshInput", true);

	/** Waits for the GPU after every frame so no frames queue up (lower latency, fewer FPS). */
	public static final Option.Bool FLUSH_FRAMES = Option.bool("pvp", "flushFrames", false);

	/** Replaces the vanilla sensitivity slider with {@link #SENSITIVITY} and {@link #VERTICAL_SENSITIVITY}. */
	public static final Option.Bool PRECISE_SENSITIVITY = Option.bool("pvp", "preciseSensitivity", false);

	/** In the vanilla slider's percent (100 is the default 0.5). */
	public static final Option.IntRange SENSITIVITY = Option.intRange("pvp", "sensitivity", 1, 200, 100);

	/** Vertical speed relative to horizontal. */
	public static final Option.IntRange VERTICAL_SENSITIVITY = Option.intRange("pvp", "verticalSensitivity", 25, 200, 100);

	/** The "Sprint y agachado" card: while off, both keys behave as in vanilla. */
	public static final Option.Bool MOVEMENT_MODES = Option.bool("pvp", "movementModes", false);

	public static final Option.Choice<SprintMode> SPRINT_MODE =
		Option.choice("pvp", "sprintMode", SprintMode.class, SprintMode.TOGGLE);

	public static final Option.Choice<SneakMode> SNEAK_MODE =
		Option.choice("pvp", "sneakMode", SneakMode.class, SneakMode.NORMAL);

	/** The "Velocidad de vuelo" card: flies at {@link #FLY_SPEED_PERCENT} in creative and spectator. */
	public static final Option.Bool FLY_SPEED = Option.bool("pvp", "flySpeed", false);

	/** Relative to the speed the game would fly at (100 leaves it as it is). */
	public static final Option.IntRange FLY_SPEED_PERCENT = Option.intRange("pvp", "flySpeedPercent", 25, 500, 200);

	/**
	 * The two switches of earlier versions. Not shown anywhere: they are only read to carry them over to the modes
	 * ({@link ToggleMovement#carryOverOldToggles}), and then switched off.
	 */
	public static final Option.Bool OLD_TOGGLE_SPRINT = Option.bool("pvp", "toggleSprint", false);

	public static final Option.Bool OLD_TOGGLE_SNEAK = Option.bool("pvp", "toggleSneak", false);

	public static final List<Option<?>> ALL = Stream.concat(
		Stream.<Option<?>>of(REMOVE_HIT_DELAY, RAW_INPUT, FRESH_INPUT, FLUSH_FRAMES, PRECISE_SENSITIVITY, SENSITIVITY,
			VERTICAL_SENSITIVITY, MOVEMENT_MODES, SPRINT_MODE, SNEAK_MODE, FLY_SPEED, FLY_SPEED_PERCENT,
			OLD_TOGGLE_SPRINT, OLD_TOGGLE_SNEAK),
		MovementStatusElement.options().stream()).toList();

	private PvpOptions() {
	}
}
