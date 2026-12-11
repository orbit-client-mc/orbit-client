package me.hazch.pvpclient.waypoints;

import java.util.Objects;

/**
 * A waypoint the server put on screen. It only lives while connected and is never saved.
 *
 * @param world          the server's name for the world it is in
 * @param preventRemoval the player may hide it but not delete it
 */
public record ServerWaypoint(String name, String world, int x, int y, int z, int rgb, boolean hidden,
		boolean preventRemoval) {

	public ServerWaypoint {
		Objects.requireNonNull(world, "world");
		// The same limits as the player's own waypoints.
		new Waypoint(name, x, y, z, 0, rgb, true);
	}

	public ServerWaypoint withHidden(boolean isHidden) {
		return new ServerWaypoint(name, world, x, y, z, rgb, isHidden, preventRemoval);
	}
}
