package me.hazch.pvpclient.pvp.movement;

import me.hazch.pvpclient.core.config.Option;

/**
 * Options of the movement status element, under {@code "pvp"} in {@code pvpclient.json}, declared once for both
 * clients so their keys, defaults and ranges cannot drift apart. The element registers them in its {@code options()}.
 */
public final class MovementStatusOptions {

	/** Whether the status is written in brackets. */
	public static final Option.Bool BRACKETS = Option.bool("pvp", "movementStatusBrackets", true);

	private MovementStatusOptions() {
	}
}
