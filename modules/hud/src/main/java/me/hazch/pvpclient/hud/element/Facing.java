package me.hazch.pvpclient.hud.element;

/** Spanish name of a horizontal facing, alone or with the axis it moves along. */
final class Facing {

	private Facing() {
	}

	/** @param direction constant name of the vanilla direction ("NORTH", "SOUTH", "WEST", "EAST") */
	static String label(String direction) {
		return switch (direction) {
			case "NORTH" -> "Norte (-Z)";
			case "SOUTH" -> "Sur (+Z)";
			case "WEST" -> "Oeste (-X)";
			case "EAST" -> "Este (+X)";
			default -> direction;
		};
	}

	/** The name alone. */
	static String name(String direction) {
		return switch (direction) {
			case "NORTH" -> "Norte";
			case "SOUTH" -> "Sur";
			case "WEST" -> "Oeste";
			case "EAST" -> "Este";
			default -> direction;
		};
	}
}
