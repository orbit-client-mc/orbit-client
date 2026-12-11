package me.hazch.pvpclient.waypoints;

/** A label to draw in the world, whatever it comes from. */
public record Marker(String name, double x, double y, double z, int rgb) {

	private static final double CENTRE = 0.5;
	/** The label floats above the marked block, not inside the floor. */
	private static final double LIFT = 1.0;

	public static Marker aboveBlock(String name, int x, int y, int z, int rgb) {
		return new Marker(name, x + CENTRE, y + LIFT, z + CENTRE, rgb);
	}
}
