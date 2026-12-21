package me.hazch.pvpclient.waypoints;

import java.util.Map;
import java.util.OptionalInt;

/**
 * The number a waypoint keeps for its dimension, which is the one 1.8.9 uses (0, -1 and 1), so both clients read
 * the same file. 26.x names dimensions instead: the three vanilla ones map to those numbers, by the level's name or
 * else by its dimension type, which is what 1.8.9 servers send for extra worlds of the same kind. Any other
 * dimension has no number the file can hold.
 */
public final class WaypointDimensions {

	public static final int OVERWORLD = 0;
	public static final int NETHER = -1;
	public static final int END = 1;

	private static final Map<String, Integer> LEVELS = Map.of(
		"minecraft:overworld", OVERWORLD,
		"minecraft:the_nether", NETHER,
		"minecraft:the_end", END);
	private static final Map<String, Integer> TYPES = Map.of(
		"minecraft:overworld", OVERWORLD,
		"minecraft:overworld_caves", OVERWORLD,
		"minecraft:the_nether", NETHER,
		"minecraft:the_end", END);

	private WaypointDimensions() {
	}

	/**
	 * @param level the level's id, such as {@code minecraft:the_nether}
	 * @param type  the id of its dimension type, or null when the game has none for it
	 */
	public static OptionalInt of(String level, String type) {
		Integer byLevel = level == null ? null : LEVELS.get(level);
		if (byLevel != null) {
			return OptionalInt.of(byLevel);
		}
		Integer byType = type == null ? null : TYPES.get(type);
		return byType == null ? OptionalInt.empty() : OptionalInt.of(byType);
	}
}
