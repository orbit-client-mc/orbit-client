package me.hazch.pvpclient.pvp;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.pvp.movement.MovementStatusElement;
import me.hazch.pvpclient.pvp.movement.SneakMode;
import me.hazch.pvpclient.pvp.movement.SprintMode;
import me.hazch.pvpclient.pvp.movement.ToggleMovement;

/**
 * The PvP options only 1.8.9 has, next to the shared {@link PvpOptions}: on 26.3 raw input, the 1.8 input fixes, the
 * hit delay and hold or toggle for sprint and sneak are the game's own.
 */
public final class LegacyPvpOptions {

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

	public static final Option.Choice<SprintMode> SPRINT_MODE =
		Option.choice("pvp", "sprintMode", SprintMode.class, SprintMode.TOGGLE);

	public static final Option.Choice<SneakMode> SNEAK_MODE =
		Option.choice("pvp", "sneakMode", SneakMode.class, SneakMode.NORMAL);

	/**
	 * The two switches of earlier versions. Not shown anywhere: they are only read to carry them over to the modes
	 * ({@link ToggleMovement#carryOverOldToggles}), and then switched off.
	 */
	public static final Option.Bool OLD_TOGGLE_SPRINT = Option.bool("pvp", "toggleSprint", false);

	public static final Option.Bool OLD_TOGGLE_SNEAK = Option.bool("pvp", "toggleSneak", false);

	/** Every option of the 1.8.9 module: the shared ones, the ones above and the movement status element's. */
	public static final List<Option<?>> ALL = Stream.of(PvpOptions.ALL,
		List.<Option<?>>of(REMOVE_HIT_DELAY, RAW_INPUT, FRESH_INPUT, FLUSH_FRAMES, SPRINT_MODE, SNEAK_MODE,
			OLD_TOGGLE_SPRINT, OLD_TOGGLE_SNEAK),
		MovementStatusElement.options()).<Option<?>>flatMap(List::stream).toList();

	private LegacyPvpOptions() {
	}
}
