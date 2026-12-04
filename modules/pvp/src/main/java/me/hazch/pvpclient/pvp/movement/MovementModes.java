package me.hazch.pvpclient.pvp.movement;

import java.util.Optional;

/** The mode of each movement key. */
record MovementModes(SprintMode sprint, SneakMode sneak) {

	private static final MovementModes VANILLA = new MovementModes(SprintMode.NORMAL, SneakMode.NORMAL);

	/** What applies: the chosen modes while the card is on, vanilla keys while it is off. */
	static MovementModes effective(boolean enabled, SprintMode sprint, SneakMode sneak) {
		return enabled ? new MovementModes(sprint, sneak) : VANILLA;
	}

	/**
	 * What the two on/off settings of earlier versions become. Empty when neither is on, which is also the case
	 * once they have been carried over and switched off.
	 */
	static Optional<MovementModes> fromOldToggles(boolean toggleSprint, boolean toggleSneak) {
		if (!toggleSprint && !toggleSneak) {
			return Optional.empty();
		}
		return Optional.of(new MovementModes(toggleSprint ? SprintMode.TOGGLE : SprintMode.NORMAL,
			toggleSneak ? SneakMode.TOGGLE : SneakMode.NORMAL));
	}
}
