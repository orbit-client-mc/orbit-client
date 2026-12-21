package me.hazch.pvpclient.pvp.movement;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.pvp.LegacyPvpOptions;
import me.hazch.pvpclient.pvp.PvpOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;

/**
 * The sprint and sneak modes, with the vanilla keys. Only the movement code sees what a mode adds: the key
 * bindings themselves are never written, so screens, rebinding and the key resync keep working as before.
 * Client thread only.
 */
public final class ToggleMovement {

	private static final ToggleKey SPRINT = new ToggleKey();
	private static final ToggleKey SNEAK = new ToggleKey();

	private ToggleMovement() {
	}

	/** Once per player tick, before the movement keys are read. */
	public static void readPresses(GameOptions options) {
		MovementModes modes = modes();
		read(SPRINT, options.sprintKey, modes.sprint() == SprintMode.TOGGLE);
		read(SNEAK, options.sneakKey, modes.sneak() == SneakMode.TOGGLE);
	}

	/** Presses are consumed even while off, so none are left waiting for when it is switched on. */
	private static void read(ToggleKey toggle, KeyBinding binding, boolean toggles) {
		int presses = 0;
		while (binding.consumeClick()) {
			presses++;
		}
		if (toggles) {
			toggle.presses(presses);
		} else {
			toggle.reset();
		}
	}

	/** Leaving the world releases both. */
	public static void tickWorld(Minecraft minecraft) {
		if (minecraft.world == null) {
			SPRINT.reset();
			SNEAK.reset();
		}
	}

	public static boolean sprintDown(boolean held) {
		return modes().sprint().isDown(held, SPRINT);
	}

	/** With a screen open only a held key sneaks, as in vanilla; the latch comes back when it closes. */
	public static boolean sneakDown(boolean held, boolean screenOpen) {
		return SNEAK.isDown(held, modes().sneak() == SneakMode.TOGGLE && !screenOpen);
	}

	static boolean sprintAlways() {
		return modes().sprint() == SprintMode.ALWAYS;
	}

	static boolean sprintLatched() {
		return modes().sprint() == SprintMode.TOGGLE && SPRINT.latched();
	}

	static boolean sneakLatched() {
		return modes().sneak() == SneakMode.TOGGLE && SNEAK.latched();
	}

	/** Once, for settings saved when sprint and sneak were two separate switches. Needs the config loaded. */
	public static void carryOverOldToggles() {
		MovementModes.fromOldToggles(ClientConfig.get(LegacyPvpOptions.OLD_TOGGLE_SPRINT),
			ClientConfig.get(LegacyPvpOptions.OLD_TOGGLE_SNEAK)).ifPresent(modes -> {
				ClientConfig.set(LegacyPvpOptions.SPRINT_MODE, modes.sprint());
				ClientConfig.set(LegacyPvpOptions.SNEAK_MODE, modes.sneak());
				ClientConfig.set(PvpOptions.MOVEMENT_MODES, true);
				// Last, so that an interrupted start carries them over again instead of losing them.
				ClientConfig.set(LegacyPvpOptions.OLD_TOGGLE_SPRINT, false);
				ClientConfig.set(LegacyPvpOptions.OLD_TOGGLE_SNEAK, false);
			});
	}

	private static MovementModes modes() {
		return MovementModes.effective(ClientConfig.get(PvpOptions.MOVEMENT_MODES),
			ClientConfig.get(LegacyPvpOptions.SPRINT_MODE), ClientConfig.get(LegacyPvpOptions.SNEAK_MODE));
	}
}
