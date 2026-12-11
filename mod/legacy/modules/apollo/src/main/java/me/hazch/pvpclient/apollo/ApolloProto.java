package me.hazch.pvpclient.apollo;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import me.hazch.pvpclient.core.log.ThrottledLogger;
import me.hazch.pvpclient.waypoints.ServerWaypoint;
import org.apache.logging.log4j.LogManager;

/**
 * Reads the protobuf form of Apollo messages, which the official plugin sends on {@code lunar:apollo}: each is a
 * {@code google.protobuf.Any}. Everything here comes from a server and is not trusted.
 *
 * <p>This is the client's own reader of the wire format; no Apollo or protobuf library is used or shipped. The
 * field numbers below are those of the plugin's generated classes, and the tests read bytes those classes wrote.
 */
public final class ApolloProto {

	private static final int ANY_TYPE = 1;
	private static final int ANY_VALUE = 2;

	private static final int SETTINGS_LIST = 1;
	private static final int SETTINGS_MODULE = 2;
	private static final int SETTINGS_ENABLE = 3;
	private static final int SETTINGS_PROPERTIES = 4;
	private static final int ENTRY_KEY = 1;
	private static final int ENTRY_VALUE = 2;
	/** The yes/no case of {@code google.protobuf.Value}; the other kinds of option are not read. */
	private static final int VALUE_BOOL = 4;

	private static final int WORLD_NAME = 1;
	private static final int WAYPOINT_NAME = 1;
	private static final int WAYPOINT_LOCATION = 2;
	private static final int WAYPOINT_COLOR = 3;
	private static final int WAYPOINT_PREVENT_REMOVAL = 4;
	private static final int WAYPOINT_HIDDEN = 5;
	private static final int LOCATION_WORLD = 1;
	private static final int LOCATION_X = 2;
	private static final int LOCATION_Y = 3;
	private static final int LOCATION_Z = 4;
	private static final int COLOR_ARGB = 1;

	private static final String SETTINGS = "configurable.v1.OverrideConfigurableSettingsMessage";
	private static final String WORLD = "player.v1.UpdatePlayerWorldMessage";
	private static final String DISPLAY = "waypoint.v1.DisplayWaypointMessage";
	private static final String REMOVE = "waypoint.v1.RemoveWaypointMessage";
	private static final String SHOW = "waypoint.v1.ShowWaypointMessage";
	private static final String HIDE = "waypoint.v1.HideWaypointMessage";
	private static final String RESET = "waypoint.v1.ResetWaypointsMessage";
	private static final Set<String> USED = Set.of(SETTINGS, WORLD, DISPLAY, REMOVE, SHOW, HIDE, RESET);
	private static final ThrottledLogger LOG = new ThrottledLogger(LogManager.getLogger("PvPClient/Apollo"));

	private ApolloProto() {
	}

	/**
	 * Whether this is one of the messages the client reads, from its type alone. The official plugin sends many
	 * others (name tags, team mates, cooldowns), which are not worth reading further.
	 */
	public static boolean isUsed(byte[] data) {
		if (data.length > ApolloJson.MAX_BYTES) {
			return false;
		}
		try {
			return USED.contains(shortType(ProtoFields.read(data)));
		} catch (ProtoFields.Malformed e) {
			return false;
		}
	}

	/** Empty for a message that is broken, too big, or of a kind this client does not use. */
	public static Optional<ApolloMessage> parse(byte[] data) {
		if (data.length > ApolloJson.MAX_BYTES) {
			return Optional.empty();
		}
		try {
			ProtoFields any = ProtoFields.read(data);
			String type = shortType(any);
			return USED.contains(type) ? message(type, ProtoFields.read(any.bytes(ANY_VALUE))) : Optional.empty();
		} catch (ProtoFields.Malformed | IllegalArgumentException e) {
			// IllegalArgumentException: the waypoint refuses a position outside the world.
			return Optional.empty();
		}
	}

	private static String shortType(ProtoFields any) {
		String type = any.text(ANY_TYPE);
		return type.startsWith(ApolloFields.TYPE_PREFIX) ? type.substring(ApolloFields.TYPE_PREFIX.length()) : "";
	}

	private static Optional<ApolloMessage> message(String type, ProtoFields body) {
		return switch (type) {
			case SETTINGS -> Optional.of(moduleSettings(body));
			case WORLD -> ApolloFields.worldName(body.text(WORLD_NAME)).map(ApolloMessage.World::new);
			case DISPLAY -> waypoint(body).map(ApolloMessage.DisplayWaypoint::new);
			case REMOVE -> name(body).map(ApolloMessage.RemoveWaypoint::new);
			case SHOW -> name(body).map(n -> new ApolloMessage.SetWaypointHidden(n, false));
			case HIDE -> name(body).map(n -> new ApolloMessage.SetWaypointHidden(n, true));
			case RESET -> Optional.of(new ApolloMessage.ResetWaypoints());
			default -> Optional.empty();
		};
	}

	private static ApolloMessage moduleSettings(ProtoFields body) {
		Map<String, ApolloMessage.Module> modules = new HashMap<>();
		for (ProtoFields.Repeated entry : body.repeated(SETTINGS_LIST)) {
			// A broken entry is skipped: dropping the message would lose the server's restrictions with it.
			try {
				addModule(modules, entry.read());
			} catch (ProtoFields.Malformed e) {
				LOG.warn("module", "Left out a broken entry of the server's module settings: {}", e.getMessage());
			}
		}
		return new ApolloMessage.ModuleSettings(modules);
	}

	private static void addModule(Map<String, ApolloMessage.Module> modules, ProtoFields entry) {
		String module = entry.text(SETTINGS_MODULE);
		if (module.isEmpty()) {
			return;
		}
		Map<String, Boolean> flags = new HashMap<>();
		for (ProtoFields.Repeated property : entry.repeated(SETTINGS_PROPERTIES)) {
			if (flags.size() < ApolloFields.MAX_FLAGS) {
				addFlag(flags, property);
			}
		}
		modules.put(module, new ApolloMessage.Module(entry.bool(SETTINGS_ENABLE), flags, entry.has(SETTINGS_PROPERTIES)));
	}

	/**
	 * A broken option is left out by itself. Dropping its module would lose what the server forbids with it: an
	 * option that cannot be read counts as not allowed.
	 */
	private static void addFlag(Map<String, Boolean> flags, ProtoFields.Repeated property) {
		try {
			ProtoFields pair = property.read();
			ProtoFields value = pair.message(ENTRY_VALUE);
			if (value.has(VALUE_BOOL)) {
				flags.put(pair.text(ENTRY_KEY), value.bool(VALUE_BOOL));
			}
		} catch (ProtoFields.Malformed e) {
			LOG.warn("option", "Left out a broken option of a server module: {}", e.getMessage());
		}
	}

	private static Optional<ServerWaypoint> waypoint(ProtoFields body) {
		Optional<String> name = name(body);
		ProtoFields location = body.message(WAYPOINT_LOCATION);
		Optional<String> world = ApolloFields.worldName(location.text(LOCATION_WORLD));
		if (name.isEmpty() || world.isEmpty()) {
			return Optional.empty();
		}
		int rgb = body.has(WAYPOINT_COLOR)
			? body.message(WAYPOINT_COLOR).int32(COLOR_ARGB) & ApolloFields.WHITE
			: ApolloFields.WHITE;
		return Optional.of(new ServerWaypoint(name.get(), world.get(), location.sint32(LOCATION_X),
			location.sint32(LOCATION_Y), location.sint32(LOCATION_Z), rgb, body.bool(WAYPOINT_HIDDEN),
			body.bool(WAYPOINT_PREVENT_REMOVAL)));
	}

	private static Optional<String> name(ProtoFields body) {
		return ApolloFields.name(body.text(WAYPOINT_NAME));
	}
}
