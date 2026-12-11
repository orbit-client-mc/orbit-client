package me.hazch.pvpclient.apollo;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import me.hazch.pvpclient.waypoints.ServerWaypoint;

/**
 * Reads the JSON form of Apollo messages ({@code apollo:json}). Everything here comes from a server and is not
 * trusted: size and nesting are checked before parsing, and a message with anything out of place is dropped.
 * Field names may be written in snake_case or camelCase, and a field at its default may be missing.
 */
public final class ApolloJson {

	public static final int MAX_BYTES = 64 * 1024;
	private static final int MAX_DEPTH = 12;
	private static final TypeAdapter<JsonElement> ELEMENTS = new Gson().getAdapter(JsonElement.class);

	private ApolloJson() {
	}

	/** Empty for a message that is broken, too big, or of a kind this client does not use. */
	public static Optional<ApolloMessage> parse(byte[] data) {
		if (data.length > MAX_BYTES) {
			return Optional.empty();
		}
		String text = new String(data, StandardCharsets.UTF_8);
		if (isNestedTooDeeply(text)) {
			return Optional.empty();
		}
		try {
			JsonElement root = readStrictly(text);
			return root.isJsonObject() ? message(root.getAsJsonObject()) : Optional.empty();
		} catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException e) {
			return Optional.empty();
		}
	}

	/**
	 * One value of standard JSON and nothing after it. Gson's usual entry points are lenient, and then the nesting
	 * count could be fooled; a {@code JsonReader} starts out strict and the adapter leaves it that way.
	 */
	private static JsonElement readStrictly(String text) throws IOException {
		try (JsonReader reader = new JsonReader(new StringReader(text))) {
			JsonElement root = ELEMENTS.read(reader);
			if (reader.peek() != JsonToken.END_DOCUMENT) {
				throw new JsonParseException("Something follows the message");
			}
			return root;
		}
	}

	/**
	 * Checked before parsing: building a tree from thousands of open brackets can overflow the stack. The count
	 * holds because the parser is strict, where a quote can only open or close a string.
	 */
	private static boolean isNestedTooDeeply(String text) {
		int depth = 0;
		boolean inText = false;
		for (int i = 0; i < text.length(); i++) {
			char chr = text.charAt(i);
			if (inText) {
				if (chr == '\\') {
					i++;
				} else if (chr == '"') {
					inText = false;
				}
			} else if (chr == '"') {
				inText = true;
			} else if (chr == '{' || chr == '[') {
				if (++depth > MAX_DEPTH) {
					return true;
				}
			} else if (chr == '}' || chr == ']') {
				depth--;
			}
		}
		return false;
	}

	private static Optional<ApolloMessage> message(JsonObject json) {
		String type = string(json.get("@type")).orElse("");
		if (!type.startsWith(ApolloFields.TYPE_PREFIX)) {
			return Optional.empty();
		}
		return switch (type.substring(ApolloFields.TYPE_PREFIX.length())) {
			case "configurable.v1.OverrideConfigurableSettingsMessage" -> moduleSettings(json);
			case "player.v1.UpdatePlayerWorldMessage" -> worldName(json.get("world")).map(ApolloMessage.World::new);
			case "waypoint.v1.DisplayWaypointMessage" -> waypoint(json).map(ApolloMessage.DisplayWaypoint::new);
			case "waypoint.v1.RemoveWaypointMessage" -> name(json).map(ApolloMessage.RemoveWaypoint::new);
			case "waypoint.v1.ShowWaypointMessage" -> name(json).map(n -> new ApolloMessage.SetWaypointHidden(n, false));
			case "waypoint.v1.HideWaypointMessage" -> name(json).map(n -> new ApolloMessage.SetWaypointHidden(n, true));
			case "waypoint.v1.ResetWaypointsMessage" -> Optional.of(new ApolloMessage.ResetWaypoints());
			default -> Optional.empty();
		};
	}

	private static Optional<ApolloMessage> moduleSettings(JsonObject json) {
		if (!(field(json, "configurable_settings", "configurableSettings") instanceof JsonArray settings)) {
			return Optional.empty();
		}
		Map<String, ApolloMessage.Module> modules = new HashMap<>();
		// An odd entry is skipped: dropping the message would lose the server's restrictions with it.
		for (JsonElement element : settings) {
			if (element instanceof JsonObject entry && isFlagOrMissing(entry.get("enable"))) {
				string(field(entry, "apollo_module", "apolloModule"))
					.ifPresent(module -> modules.put(module, module(entry)));
			}
		}
		return Optional.of(new ApolloMessage.ModuleSettings(modules));
	}

	private static ApolloMessage.Module module(JsonObject entry) {
		JsonElement properties = entry.get("properties");
		boolean hasSettings = properties instanceof JsonObject object && !object.entrySet().isEmpty();
		return new ApolloMessage.Module(flag(entry.get("enable")), flags(properties), hasSettings);
	}

	private static Map<String, Boolean> flags(JsonElement properties) {
		Map<String, Boolean> flags = new HashMap<>();
		if (properties instanceof JsonObject object) {
			for (Map.Entry<String, JsonElement> property : object.entrySet()) {
				if (flags.size() < ApolloFields.MAX_FLAGS && property.getValue() instanceof JsonPrimitive value && value.isBoolean()) {
					flags.put(property.getKey(), value.getAsBoolean());
				}
			}
		}
		return flags;
	}

	private static Optional<ServerWaypoint> waypoint(JsonObject json) {
		Optional<String> name = name(json);
		if (name.isEmpty() || !(json.get("location") instanceof JsonObject location)) {
			return Optional.empty();
		}
		Optional<String> world = worldName(location.get("world"));
		Optional<Integer> x = integer(location.get("x"));
		Optional<Integer> y = integer(location.get("y"));
		Optional<Integer> z = integer(location.get("z"));
		if (world.isEmpty() || x.isEmpty() || y.isEmpty() || z.isEmpty()) {
			return Optional.empty();
		}
		// The constructor refuses positions outside the world.
		return Optional.of(new ServerWaypoint(name.get(), world.get(), x.get(), y.get(), z.get(), rgb(json.get("color")),
			flag(json.get("hidden")), flag(field(json, "prevent_removal", "preventRemoval"))));
	}

	/** {@code {"color": argb}}, a signed int that is negative when opaque; the alpha is not used. */
	private static int rgb(JsonElement color) {
		if (!(color instanceof JsonObject object)) {
			return ApolloFields.WHITE;
		}
		return integer(object.get("color")).map(argb -> argb & ApolloFields.WHITE).orElse(ApolloFields.WHITE);
	}

	private static Optional<String> name(JsonObject json) {
		return string(json.get("name")).flatMap(ApolloFields::name);
	}

	private static Optional<String> worldName(JsonElement value) {
		return string(value).flatMap(ApolloFields::worldName);
	}

	private static JsonElement field(JsonObject json, String snakeCase, String camelCase) {
		JsonElement value = json.get(snakeCase);
		return value != null ? value : json.get(camelCase);
	}

	private static Optional<String> string(JsonElement value) {
		return value instanceof JsonPrimitive primitive && primitive.isString()
			? Optional.of(primitive.getAsString())
			: Optional.empty();
	}

	private static boolean isFlagOrMissing(JsonElement value) {
		return value == null || value instanceof JsonPrimitive primitive && primitive.isBoolean();
	}

	private static boolean flag(JsonElement value) {
		return value instanceof JsonPrimitive primitive && primitive.isBoolean() && primitive.getAsBoolean();
	}

	/** A missing number is zero; anything that is not a whole number fitting an int is refused. */
	private static Optional<Integer> integer(JsonElement value) {
		if (value == null) {
			return Optional.of(0);
		}
		if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
			return Optional.empty();
		}
		double number = primitive.getAsDouble();
		boolean whole = number == Math.rint(number) && number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE;
		return whole ? Optional.of((int) number) : Optional.empty();
	}
}
