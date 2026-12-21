package me.hazch.pvpclient.waypoints;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

public final class WaypointOptions {

	public static final Option.Bool ENABLED = Option.bool("waypoints", "enabled", true);
	public static final Option.Bool SHOW_DISTANCE = Option.bool("waypoints", "distance", true);
	public static final Option.Bool BACKGROUND = Option.bool("waypoints", "background", true);
	public static final Option.IntRange SIZE = Option.intRange("waypoints", "size", 50, 200, 100);

	public static final List<Option<?>> ALL = List.of(ENABLED, SHOW_DISTANCE, BACKGROUND, SIZE);

	private WaypointOptions() {
	}
}
