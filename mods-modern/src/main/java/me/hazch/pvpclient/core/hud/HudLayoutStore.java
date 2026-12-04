package me.hazch.pvpclient.core.hud;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import me.hazch.pvpclient.core.config.JsonFiles;
import org.apache.logging.log4j.Logger;

/**
 * Loads and saves {@code pvpclient-hud.json}: one {@link HudPlacement} per element key ({@code "hud.fps"}).
 *
 * <ul>
 *   <li>Elements not stored yet use their default placement; only what the player changed is written.</li>
 *   <li>Entries of elements that are not installed are kept, so removing a mod does not lose its layout.</li>
 *   <li>Invalid entries are dropped (and logged); a corrupt file is moved aside, a newer schema is never
 *       overwritten.</li>
 *   <li>Changes stay in memory until {@link #save} (the editor saves when it closes).</li>
 * </ul>
 *
 * <p>Placements are held in an immutable snapshot replaced on change, so the HUD reads it every frame safely.
 */
public final class HudLayoutStore {

	public static final int SCHEMA = 1;

	private static final String SCHEMA_KEY = "schema";
	private static final String ELEMENTS_KEY = "elements";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path file;
	private final Logger logger;
	private final boolean readOnly;
	private volatile Map<String, HudPlacement> placements;

	private HudLayoutStore(Path file, Logger logger, Map<String, HudPlacement> placements, boolean readOnly) {
		this.file = file;
		this.logger = logger;
		this.placements = Map.copyOf(placements);
		this.readOnly = readOnly;
	}

	public static HudLayoutStore load(Path file, Logger logger) {
		Objects.requireNonNull(file, "file");
		Objects.requireNonNull(logger, "logger");
		JsonObject root = JsonFiles.readObject(file, logger);
		JsonElement schemaValue = root.get(SCHEMA_KEY);
		boolean numeric = schemaValue != null && schemaValue.isJsonPrimitive() && schemaValue.getAsJsonPrimitive().isNumber();
		int schema = numeric ? schemaValue.getAsInt() : SCHEMA;
		if (schema > SCHEMA) {
			logger.warn("{} was written by a newer PvPClient (schema {} > {}); using the default HUD and leaving the file untouched",
				file, schema, SCHEMA);
			return new HudLayoutStore(file, logger, Map.of(), true);
		}
		JsonElement elements = root.get(ELEMENTS_KEY);
		Map<String, HudPlacement> placements = elements != null && elements.isJsonObject()
			? decodeAll(elements.getAsJsonObject(), file, logger)
			: Map.of();
		return new HudLayoutStore(file, logger, placements, false);
	}

	private static Map<String, HudPlacement> decodeAll(JsonObject elements, Path file, Logger logger) {
		Map<String, HudPlacement> placements = new HashMap<>();
		for (Map.Entry<String, JsonElement> entry : elements.entrySet()) {
			Optional<HudPlacement> placement = decode(entry.getValue());
			if (placement.isPresent()) {
				placements.put(entry.getKey(), placement.get());
			} else {
				logger.warn("Invalid HUD placement for {} in {}; using its default", entry.getKey(), file);
			}
		}
		return placements;
	}

	/** True when the file was written by a newer schema, so no change here is kept. */
	public boolean isReadOnly() {
		return readOnly;
	}

	/** The changed placements by element key, as they are saved. The copy is the caller's. */
	public JsonObject snapshot() {
		JsonObject elements = new JsonObject();
		placements.entrySet().stream()
			.sorted(Map.Entry.comparingByKey())
			.forEach(entry -> elements.add(entry.getKey(), encode(entry.getValue())));
		return elements;
	}

	/**
	 * Replaces the whole layout with a {@link #snapshot} and saves it; invalid entries are dropped.
	 *
	 * @return whether it reached the file; the new layout holds in memory either way
	 */
	public synchronized boolean replaceAll(JsonObject elements) {
		placements = Map.copyOf(decodeAll(Objects.requireNonNull(elements, "elements"), file, logger));
		return save();
	}

	/** The stored placement, or {@code defaults} when the player never changed it. */
	public HudPlacement placement(String key, HudPlacement defaults) {
		HudPlacement stored = placements.get(key);
		return stored != null ? stored : defaults;
	}

	public synchronized void put(String key, HudPlacement placement) {
		Objects.requireNonNull(key, "key");
		Objects.requireNonNull(placement, "placement");
		Map<String, HudPlacement> next = new HashMap<>(placements);
		next.put(key, placement);
		placements = Map.copyOf(next);
	}

	/** Back to defaults for every element (installed or not). */
	public synchronized void clear() {
		placements = Map.of();
	}

	/** @return whether the file was written */
	public synchronized boolean save() {
		if (readOnly) {
			return false;
		}
		JsonObject root = new JsonObject();
		root.addProperty(SCHEMA_KEY, SCHEMA);
		root.add(ELEMENTS_KEY, snapshot());
		try {
			JsonFiles.writeAtomically(file, GSON.toJson(root));
			return true;
		} catch (IOException e) {
			logger.error("Could not save {}", file, e);
			return false;
		}
	}

	static JsonObject encode(HudPlacement placement) {
		JsonObject json = new JsonObject();
		json.addProperty("visible", placement.visible());
		json.addProperty("anchor", placement.anchor().name().toLowerCase(Locale.ROOT));
		json.addProperty("x", placement.x());
		json.addProperty("y", placement.y());
		json.addProperty("scale", placement.scale());
		return json;
	}

	static Optional<HudPlacement> decode(JsonElement json) {
		if (json == null || !json.isJsonObject()) {
			return Optional.empty();
		}
		JsonObject object = json.getAsJsonObject();
		try {
			JsonElement shown = object.get("visible");
			if (shown == null || !shown.isJsonPrimitive() || !shown.getAsJsonPrimitive().isBoolean()) {
				return Optional.empty();
			}
			boolean visible = shown.getAsBoolean();
			HudAnchor anchor = HudAnchor.valueOf(object.get("anchor").getAsString().toUpperCase(Locale.ROOT));
			int x = object.get("x").getAsInt();
			int y = object.get("y").getAsInt();
			float scale = object.get("scale").getAsFloat();
			if (Float.isNaN(scale) || Float.isInfinite(scale)) {
				return Optional.empty();
			}
			return Optional.of(new HudPlacement(visible, anchor, x, y, scale));
		} catch (RuntimeException e) {
			return Optional.empty();
		}
	}
}
