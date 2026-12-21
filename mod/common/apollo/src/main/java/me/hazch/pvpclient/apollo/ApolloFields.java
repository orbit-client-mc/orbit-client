package me.hazch.pvpclient.apollo;

import java.util.Optional;

import me.hazch.pvpclient.waypoints.Waypoint;
import me.hazch.pvpclient.waypoints.WaypointText;

/** What both forms of Apollo's messages share: their names and how the server's text is cleaned. */
final class ApolloFields {

	/** A message's type is this followed by its short name. */
	static final String TYPE_PREFIX = "type.googleapis.com/lunarclient.apollo.";
	static final int MAX_FLAGS = 64;
	/** White, and the mask that leaves out a colour's alpha. */
	static final int WHITE = 0xFFFFFF;
	private static final int MAX_WORLD_NAME = 64;

	private ApolloFields() {
	}

	/** A waypoint's name; empty when nothing readable is left of it. */
	static Optional<String> name(String raw) {
		return clean(raw, Waypoint.MAX_NAME);
	}

	/** Cleaned the same way for the player's world and a waypoint's, so the two still match. */
	static Optional<String> worldName(String raw) {
		return clean(raw, MAX_WORLD_NAME);
	}

	private static Optional<String> clean(String raw, int maxLength) {
		return Optional.of(WaypointText.clean(raw, maxLength)).filter(cleaned -> !cleaned.isEmpty());
	}
}
