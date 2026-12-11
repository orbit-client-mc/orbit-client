package me.hazch.pvpclient.hud.element;

import me.hazch.pvpclient.hud.HudTexts;

/** Name of a horizontal facing in the game's language, alone or with the axis it moves along. */
final class Facing {

	private Facing() {
	}

	/** @param direction constant name of the vanilla direction ("NORTH", "SOUTH", "WEST", "EAST") */
	static String label(String direction) {
		return switch (direction) {
			case "NORTH" -> HudTexts.NORTH_AXIS.get();
			case "SOUTH" -> HudTexts.SOUTH_AXIS.get();
			case "WEST" -> HudTexts.WEST_AXIS.get();
			case "EAST" -> HudTexts.EAST_AXIS.get();
			default -> direction;
		};
	}

	/** The name alone. */
	static String name(String direction) {
		return switch (direction) {
			case "NORTH" -> HudTexts.NORTH.get();
			case "SOUTH" -> HudTexts.SOUTH.get();
			case "WEST" -> HudTexts.WEST.get();
			case "EAST" -> HudTexts.EAST.get();
			default -> direction;
		};
	}
}
