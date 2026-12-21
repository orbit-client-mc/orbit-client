package me.hazch.pvpclient.waypoints;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import me.hazch.pvpclient.core.config.JsonFiles;
import me.hazch.pvpclient.core.config.Option;
import org.apache.logging.log4j.Logger;

/**
 * The player's waypoints in {@code pvpclient-waypoints.json}, by server or world. A file written by a newer
 * client, or too large to be read, is left as it is. Anything skipped while loading is preserved in a copy of the
 * file, because the next save would drop it. Render thread only.
 */
public final class WaypointStore {

	public static final int SCHEMA = 1;
	public static final int MAX_CONTEXTS = 200;
	public static final int MAX_FILE_BYTES = 2 * 1024 * 1024;

	private static final DateTimeFormatter COPY_SUFFIX = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Reads and writes the {@code "#rrggbb"} form used across the client's files. */
	private static final Option.Rgb COLOR = Option.rgb("waypoint", "color", 0);

	private final Path file;
	private final Logger logger;
	private final boolean readOnly;
	private final Map<String, WaypointBook> books;

	private WaypointStore(Path file, Logger logger, Map<String, WaypointBook> books, boolean readOnly) {
		this.file = file;
		this.logger = logger;
		this.books = books;
		this.readOnly = readOnly;
	}

	public static WaypointStore load(Path file, Logger logger) {
		Objects.requireNonNull(file, "file");
		Objects.requireNonNull(logger, "logger");
		if (isTooLarge(file, logger)) {
			return new WaypointStore(file, logger, new LinkedHashMap<>(), true);
		}
		JsonObject root = JsonFiles.readObject(file, logger);
		Optional<Integer> schema = integer(root.get("schema"));
		if (schema.isPresent() && schema.get() > SCHEMA) {
			logger.warn("{} was written by a newer PvPClient (schema {} > {}); waypoints will not be saved", file,
				schema.get(), SCHEMA);
			return new WaypointStore(file, logger, new LinkedHashMap<>(), true);
		}
		Reader reader = new Reader();
		Map<String, WaypointBook> books = reader.contexts(root.get("contexts"));
		if (reader.discarded > 0) {
			logger.warn("Skipped {} invalid entries of {}", reader.discarded, file);
			return new WaypointStore(file, logger, books, !keepCopy(file, logger));
		}
		return new WaypointStore(file, logger, books, false);
	}

	public WaypointBook book(String context) {
		WaypointBook stored = books.get(context);
		return stored != null ? stored : WaypointBook.empty();
	}

	/** @return false when this would be one server more than the file keeps */
	public boolean put(String context, WaypointBook book) {
		Objects.requireNonNull(context, "context");
		if (book.isPristine()) {
			books.remove(context);
			return true;
		}
		if (!books.containsKey(context) && books.size() >= MAX_CONTEXTS) {
			return false;
		}
		books.put(context, book);
		return true;
	}

	public boolean isReadOnly() {
		return readOnly;
	}

	/** @return false when the changes only live until the game closes */
	public boolean save() {
		if (readOnly) {
			return false;
		}
		String content = GSON.toJson(encode());
		if (content.getBytes(StandardCharsets.UTF_8).length > MAX_FILE_BYTES) {
			logger.warn("Not saving {}: it would be larger than {} bytes", file, MAX_FILE_BYTES);
			return false;
		}
		try {
			JsonFiles.writeAtomically(file, content);
			return true;
		} catch (IOException e) {
			logger.error("Could not save {}", file, e);
			return false;
		}
	}

	private static boolean isTooLarge(Path file, Logger logger) {
		try {
			if (Files.exists(file) && Files.size(file) > MAX_FILE_BYTES) {
				logger.warn("{} is larger than {} bytes; it will not be read or overwritten", file, MAX_FILE_BYTES);
				return true;
			}
			return false;
		} catch (IOException e) {
			logger.warn("Cannot tell the size of {}; it will not be read or overwritten", file, e);
			return true;
		}
	}

	private static boolean keepCopy(Path file, Logger logger) {
		Path copy = file.resolveSibling(file.getFileName() + ".discarded-" + LocalDateTime.now().format(COPY_SUFFIX));
		try {
			Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (IOException e) {
			logger.error("Could not keep a copy of {}; waypoints will not be saved", file, e);
			return false;
		}
	}

	private JsonObject encode() {
		JsonObject contexts = new JsonObject();
		books.forEach((context, book) -> {
			JsonObject profiles = new JsonObject();
			book.profiles().forEach((name, waypoints) -> {
				JsonArray array = new JsonArray();
				waypoints.forEach(waypoint -> array.add(encode(waypoint)));
				profiles.add(name, array);
			});
			JsonObject entry = new JsonObject();
			entry.addProperty("active", book.active());
			entry.add("profiles", profiles);
			contexts.add(context, entry);
		});
		JsonObject root = new JsonObject();
		root.addProperty("schema", SCHEMA);
		root.add("contexts", contexts);
		return root;
	}

	private static JsonObject encode(Waypoint waypoint) {
		JsonObject json = new JsonObject();
		json.addProperty("name", waypoint.name());
		json.addProperty("x", waypoint.x());
		json.addProperty("y", waypoint.y());
		json.addProperty("z", waypoint.z());
		json.addProperty("dimension", waypoint.dimension());
		json.add("color", COLOR.encode(waypoint.rgb()));
		json.addProperty("visible", waypoint.visible());
		return json;
	}

	/** A whole number that fits an int; empty for anything else. */
	private static Optional<Integer> integer(JsonElement value) {
		if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
			return Optional.empty();
		}
		double number = primitive.getAsDouble();
		boolean whole = number == Math.rint(number) && number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE;
		return whole ? Optional.of((int) number) : Optional.empty();
	}

	/** Decodes what is valid and counts what is not. */
	private static final class Reader {

		private int discarded;

		Map<String, WaypointBook> contexts(JsonElement json) {
			Map<String, WaypointBook> books = new LinkedHashMap<>();
			if (json == null) {
				return books;
			}
			if (!json.isJsonObject()) {
				discarded++;
				return books;
			}
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
				Optional<WaypointBook> book = books.size() < MAX_CONTEXTS ? book(entry.getValue()) : Optional.empty();
				if (book.isPresent()) {
					books.put(entry.getKey(), book.get());
				} else {
					discarded++;
				}
			}
			return books;
		}

		private Optional<WaypointBook> book(JsonElement json) {
			if (!json.isJsonObject() || !(json.getAsJsonObject().get("profiles") instanceof JsonObject stored)) {
				return Optional.empty();
			}
			Map<String, List<Waypoint>> profiles = new LinkedHashMap<>();
			for (Map.Entry<String, JsonElement> profile : stored.entrySet()) {
				String name = profile.getKey();
				if (profiles.size() < WaypointBook.MAX_PROFILES && profile.getValue().isJsonArray()
						&& !name.isEmpty() && name.equals(WaypointText.clean(name, WaypointBook.MAX_PROFILE_NAME))) {
					profiles.put(name, waypoints(profile.getValue().getAsJsonArray()));
				} else {
					discarded++;
				}
			}
			if (profiles.isEmpty()) {
				return Optional.empty();
			}
			JsonElement active = json.getAsJsonObject().get("active");
			String wanted = active instanceof JsonPrimitive text && text.isString() ? text.getAsString() : null;
			String chosen = wanted != null && profiles.containsKey(wanted) ? wanted : profiles.keySet().iterator().next();
			return Optional.of(new WaypointBook(chosen, profiles));
		}

		private List<Waypoint> waypoints(JsonArray array) {
			List<Waypoint> waypoints = new ArrayList<>();
			for (JsonElement element : array) {
				Optional<Waypoint> waypoint =
					waypoints.size() < WaypointBook.MAX_WAYPOINTS ? waypoint(element) : Optional.empty();
				waypoint.ifPresentOrElse(waypoints::add, () -> discarded++);
			}
			return waypoints;
		}

		private static Optional<Waypoint> waypoint(JsonElement element) {
			if (!element.isJsonObject()) {
				return Optional.empty();
			}
			JsonObject json = element.getAsJsonObject();
			Optional<Integer> x = integer(json.get("x"));
			Optional<Integer> y = integer(json.get("y"));
			Optional<Integer> z = integer(json.get("z"));
			Optional<Integer> dimension = integer(json.get("dimension"));
			Optional<Integer> color = COLOR.decode(json.get("color"));
			if (x.isEmpty() || y.isEmpty() || z.isEmpty() || dimension.isEmpty() || color.isEmpty()
					|| !(json.get("name") instanceof JsonPrimitive name) || !name.isString()) {
				return Optional.empty();
			}
			boolean isShown = !(json.get("visible") instanceof JsonPrimitive flag && flag.isBoolean()) || flag.getAsBoolean();
			try {
				return Optional.of(new Waypoint(name.getAsString(), x.get(), y.get(), z.get(), dimension.get(), color.get(),
					isShown));
			} catch (IllegalArgumentException e) {
				return Optional.empty();
			}
		}
	}
}
