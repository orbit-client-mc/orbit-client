package me.hazch.pvpclient.apollo;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import me.hazch.pvpclient.waypoints.ServerWaypoint;

/** What the client understands of what a server sends. */
public sealed interface ApolloMessage {

	/**
	 * Whether the server has a module on, with its yes/no options. {@code hasSettings} says whether it set any
	 * option at all, of any kind: the official plugin lists every module it has on, even with nothing set.
	 */
	record Module(boolean enabled, Map<String, Boolean> flags, boolean hasSettings) {
		public Module {
			flags = Map.copyOf(flags);
		}

		/** A module whose only settings are these. */
		public Module(boolean enabled, Map<String, Boolean> flags) {
			this(enabled, flags, !flags.isEmpty());
		}
	}

	record ModuleSettings(Map<String, Module> modules) implements ApolloMessage {
		public ModuleSettings {
			// Not Map.copyOf: the server picks these names, and thousands with close hashes make it quadratic.
			modules = Collections.unmodifiableMap(new HashMap<>(modules));
		}
	}

	/** The server's name for the world the player is in. */
	record World(String name) implements ApolloMessage {
	}

	record DisplayWaypoint(ServerWaypoint waypoint) implements ApolloMessage {
	}

	record RemoveWaypoint(String name) implements ApolloMessage {
	}

	record SetWaypointHidden(String name, boolean hidden) implements ApolloMessage {
	}

	record ResetWaypoints() implements ApolloMessage {
	}
}
