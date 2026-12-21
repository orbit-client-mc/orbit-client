package me.hazch.pvpclient.waypoints;

/** A place the player marked: a block of one dimension, with a name and a colour ({@code 0xRRGGBB}). */
public record Waypoint(String name, int x, int y, int z, int dimension, int rgb, boolean visible) {

	public static final int MAX_NAME = 32;
	/** The edge of a 1.8.9 world. */
	public static final int MAX_HORIZONTAL = 30_000_000;
	/** Well past the build height: the player can mark a place while flying. */
	public static final int MAX_VERTICAL = 4096;
	private static final int MAX_RGB = 0xFFFFFF;

	public Waypoint {
		if (name == null || name.isEmpty() || !name.equals(WaypointText.clean(name, MAX_NAME))) {
			throw new IllegalArgumentException("Invalid waypoint name");
		}
		if (!fits(x, y, z)) {
			throw new IllegalArgumentException("Waypoint outside the world: " + x + " " + y + " " + z);
		}
		if (rgb < 0 || rgb > MAX_RGB) {
			throw new IllegalArgumentException("Invalid waypoint colour");
		}
	}

	/** Whether a block can hold a waypoint; to ask before making one of wherever a server put the player. */
	public static boolean fits(int x, int y, int z) {
		return !outside(x, MAX_HORIZONTAL) && !outside(z, MAX_HORIZONTAL) && !outside(y, MAX_VERTICAL);
	}

	private static boolean outside(int value, int limit) {
		return value < -limit || value > limit;
	}

	public Waypoint renamed(String newName) {
		return new Waypoint(newName, x, y, z, dimension, rgb, visible);
	}

	public Waypoint recolored(int newRgb) {
		return new Waypoint(name, x, y, z, dimension, newRgb, visible);
	}

	public Waypoint shown(boolean isShown) {
		return new Waypoint(name, x, y, z, dimension, rgb, isShown);
	}
}
