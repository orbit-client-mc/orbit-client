package me.hazch.pvpclient.hud.element;

/** Spanish name of a horizontal facing with the axis it moves along. */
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
}
