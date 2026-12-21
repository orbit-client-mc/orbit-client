package me.hazch.pvpclient.waypoints;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The waypoints of the connected server, in memory only, and the name it gives the world the player is in.
 * Whatever speaks to the server fills this in and clears it when the connection ends. Render thread only.
 */
public final class ServerWaypoints {

	public static final int MAX = 100;

	private final Map<String, ServerWaypoint> byName = new LinkedHashMap<>();
	private String world;
	private long version;

	/** Adds a waypoint or replaces the one with its name. @return false when there is no room for another */
	public boolean display(ServerWaypoint waypoint) {
		if (!byName.containsKey(waypoint.name()) && byName.size() >= MAX) {
			return false;
		}
		byName.put(waypoint.name(), waypoint);
		version++;
		return true;
	}

	public void remove(String name) {
		if (byName.remove(name) != null) {
			version++;
		}
	}

	public void setHidden(String name, boolean hidden) {
		if (byName.computeIfPresent(name, (key, waypoint) -> waypoint.withHidden(hidden)) != null) {
			version++;
		}
	}

	/** The player deletes one. @return false when the server does not allow it or it is not there */
	public boolean dismiss(String name) {
		ServerWaypoint waypoint = byName.get(name);
		if (waypoint == null || waypoint.preventRemoval()) {
			return false;
		}
		remove(name);
		return true;
	}

	public void setWorld(String name) {
		world = Objects.requireNonNull(name, "name");
		version++;
	}

	/** Removes the waypoints; the world stays. */
	public void reset() {
		byName.clear();
		version++;
	}

	/** The connection ended. */
	public void clear() {
		world = null;
		reset();
	}

	public List<ServerWaypoint> all() {
		return List.copyOf(byName.values());
	}

	/** Those to draw: not hidden and in the current world; none until the server says which world that is. */
	public List<Marker> visibleHere() {
		return byName.values().stream()
			.filter(waypoint -> !waypoint.hidden() && waypoint.world().equals(world))
			.map(waypoint -> Marker.aboveBlock(waypoint.name(), waypoint.x(), waypoint.y(), waypoint.z(), waypoint.rgb()))
			.toList();
	}

	/** Changes with every change, so what is drawn is only rebuilt when needed. */
	public long version() {
		return version;
	}
}
