package me.hazch.pvpclient.core.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.apache.logging.log4j.Logger;

/**
 * Loads, validates and saves {@code pvpclient.json}.
 *
 * <ul>
 *   <li>Invalid or missing values fall back to the option's default (and are logged).</li>
 *   <li>Unknown sections and keys are preserved on save, so a module that is not installed keeps its settings.</li>
 *   <li>A file written by a newer schema is never overwritten; this session uses defaults in memory.</li>
 *   <li>A corrupt file is moved aside to {@code pvpclient.json.corrupt-<time>} and replaced with defaults.</li>
 *   <li>Saves go to a temporary file first and replace the real file in one move.</li>
 * </ul>
 *
 * <p>Values are held in an immutable snapshot that {@link #set} replaces, so reads from any thread are safe.
 *
 * <p>An option can be forced for one run with {@code -Dpvpclient.opt.<section>.<key>=<value>} (to compare two settings in the same
 * scene, say). That value is only read: it never reaches the file, which keeps what the player chose, and changing the option by
 * hand ends the override.
 */
public final class ConfigStore {

	public static final int SCHEMA = 1;
	/** The prefix of the system properties that force an option for this run. */
	public static final String OVERRIDE_PREFIX = "pvpclient.opt.";

	private static final String SCHEMA_KEY = "schema";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path file;
	private final Logger logger;
	private final Map<String, Option<?>> options;
	private final boolean readOnly;
	private volatile JsonObject stored;
	/** Keyed by option instance (identity): {@link #get} runs every frame and must not build path strings. */
	private volatile Map<Option<?>, Object> values;
	/** What is forced for this run; empty for nearly everybody, so {@link #get} only looks when there is something. */
	private volatile Map<Option<?>, Object> overrides;

	private ConfigStore(Path file, Logger logger, Map<String, Option<?>> options, JsonObject stored, Map<Option<?>, Object> values,
			Map<Option<?>, Object> overrides, boolean readOnly) {
		this.file = file;
		this.logger = logger;
		this.options = options;
		this.stored = stored;
		this.values = values;
		this.overrides = overrides;
		this.readOnly = readOnly;
	}

	public static ConfigStore load(Path file, Collection<Option<?>> declared, Logger logger) {
		return load(file, declared, logger, overridesIn(System.getProperties()));
	}

	/** The options forced by the {@code pvpclient.opt.*} properties: option path to text. */
	public static Map<String, String> overridesIn(Properties properties) {
		Map<String, String> forced = new TreeMap<>();
		for (String name : properties.stringPropertyNames()) {
			if (name.startsWith(OVERRIDE_PREFIX) && name.length() > OVERRIDE_PREFIX.length()) {
				forced.put(name.substring(OVERRIDE_PREFIX.length()), properties.getProperty(name));
			}
		}
		return forced;
	}

	/** Loads the file, with {@code forced} (option path to text) holding for this run only. */
	public static ConfigStore load(Path file, Collection<Option<?>> declared, Logger logger, Map<String, String> forced) {
		Objects.requireNonNull(file, "file");
		Objects.requireNonNull(logger, "logger");
		Objects.requireNonNull(forced, "forced");
		Map<String, Option<?>> options = index(declared);

		JsonObject root = JsonFiles.readObject(file, logger);
		JsonElement schemaValue = root.get(SCHEMA_KEY);
		boolean numeric = schemaValue != null && schemaValue.isJsonPrimitive() && schemaValue.getAsJsonPrimitive().isNumber();
		int schema = numeric ? schemaValue.getAsInt() : SCHEMA;
		boolean newer = schema > SCHEMA;
		if (newer) {
			logger.warn("{} was written by a newer PvPClient (schema {} > {}); using defaults and leaving the file untouched", file, schema, SCHEMA);
		}

		Map<Option<?>, Object> values = new IdentityHashMap<>();
		for (Option<?> option : options.values()) {
			values.put(option, newer ? option.defaultValue() : readValue(root, option, logger));
		}

		ConfigStore store = new ConfigStore(file, logger, options, newer ? new JsonObject() : root,
			Collections.unmodifiableMap(values), parseOverrides(options, forced, logger), newer);
		store.save();
		return store;
	}

	public <T> T get(Option<T> option) {
		Map<Option<?>, Object> forced = overrides;
		if (!forced.isEmpty()) {
			Object value = forced.get(option);
			if (value != null) {
				@SuppressWarnings("unchecked")
				T typed = (T) value;
				return typed;
			}
		}
		return stored(option);
	}

	/** What is saved for the option, whatever is forced for this run. */
	private <T> T stored(Option<T> option) {
		Object value = values.get(option);
		if (value == null) {
			throw new IllegalArgumentException("Option not registered: " + option.path());
		}
		@SuppressWarnings("unchecked")
		T typed = (T) value;
		return typed;
	}

	public synchronized <T> void set(Option<T> option, T value) {
		requireDeclared(option);
		if (!option.accepts(value)) {
			throw new IllegalArgumentException("Invalid value for " + option.path() + ": " + value);
		}
		Map<Option<?>, Object> next = new IdentityHashMap<>(values);
		next.put(option, value);
		values = Collections.unmodifiableMap(next);
		if (overrides.containsKey(option)) {
			Map<Option<?>, Object> rest = new IdentityHashMap<>(overrides);
			rest.remove(option);
			overrides = Collections.unmodifiableMap(rest);
		}
		save();
	}

	/** The options forced for this run, as {@code path=value}, ordered by path. */
	public List<String> sessionOverrides() {
		Map<String, String> lines = new TreeMap<>();
		for (Map.Entry<Option<?>, Object> forced : overrides.entrySet()) {
			String path = forced.getKey().path();
			lines.put(path, path + "=" + text(forced.getKey(), forced.getValue()));
		}
		return List.copyOf(lines.values());
	}

	/** True when the file was written by a newer schema, so nothing set here is kept. */
	public boolean isReadOnly() {
		return readOnly;
	}

	/**
	 * Every section as it would be saved now, without the schema: the declared options (what the player chose, not what is
	 * forced for this run) and whatever else the file holds. The copy is the caller's.
	 */
	public synchronized JsonObject snapshot() {
		JsonObject root = compose();
		root.remove(SCHEMA_KEY);
		return root;
	}

	/**
	 * Replaces every setting with those of a {@link #snapshot} in one step and saves once. An option the snapshot does not
	 * hold, or holds with an invalid value, takes its default; options forced for this run stay forced.
	 *
	 * @return whether it reached the file; the new values hold in memory either way
	 */
	public synchronized boolean replaceAll(JsonObject sections) {
		JsonObject root = Objects.requireNonNull(sections, "sections").deepCopy();
		Map<Option<?>, Object> next = new IdentityHashMap<>();
		for (Option<?> option : options.values()) {
			next.put(option, readValue(root, option, logger));
		}
		stored = root;
		values = Collections.unmodifiableMap(next);
		return save();
	}

	private synchronized boolean save() {
		if (readOnly) {
			return false;
		}
		JsonObject root = compose();
		try {
			JsonFiles.writeAtomically(file, GSON.toJson(root));
			stored = root;
			return true;
		} catch (IOException e) {
			logger.error("Could not save {}", file, e);
			return false;
		}
	}

	private JsonObject compose() {
		JsonObject root = stored.deepCopy();
		root.addProperty(SCHEMA_KEY, SCHEMA);
		for (Option<?> option : options.values()) {
			JsonObject section = root.has(option.section()) && root.get(option.section()).isJsonObject()
				? root.getAsJsonObject(option.section())
				: new JsonObject();
			section.add(option.key(), encodeCurrent(option));
			root.add(option.section(), section);
		}
		return root;
	}

	private <T> JsonElement encodeCurrent(Option<T> option) {
		return option.encode(stored(option));
	}

	private static Map<Option<?>, Object> parseOverrides(Map<String, Option<?>> options, Map<String, String> forced, Logger logger) {
		if (forced.isEmpty()) {
			return Map.of();
		}
		Map<Option<?>, Object> parsed = new IdentityHashMap<>();
		forced.forEach((path, text) -> {
			Option<?> option = options.get(path);
			if (option == null) {
				logger.warn("Ignoring -D{}{}: there is no such option", OVERRIDE_PREFIX, path);
				return;
			}
			Optional<?> value = decodeText(option, text);
			if (value.isEmpty()) {
				logger.warn("Ignoring -D{}{}={}: not a value this option accepts", OVERRIDE_PREFIX, path, text);
				return;
			}
			parsed.put(option, value.get());
		});
		if (!parsed.isEmpty()) {
			logger.warn("{} option(s) forced by -D for this run only; the file is left as it is", parsed.size());
		}
		return Collections.unmodifiableMap(parsed);
	}

	private static <T> Optional<T> decodeText(Option<T> option, String text) {
		JsonElement json;
		try {
			json = JsonParser.parseString(text);
		} catch (JsonParseException e) {
			json = new JsonPrimitive(text);
		}
		return option.decode(json).filter(option::accepts);
	}

	@SuppressWarnings("unchecked")
	private static <T> String text(Option<T> option, Object value) {
		JsonElement json = option.encode((T) value);
		return json.isJsonPrimitive() ? json.getAsString() : json.toString();
	}

	private void requireDeclared(Option<?> option) {
		if (options.get(option.path()) != option) {
			throw new IllegalArgumentException("Option not registered: " + option.path());
		}
	}

	private static Map<String, Option<?>> index(Collection<Option<?>> declared) {
		Map<String, Option<?>> byPath = new LinkedHashMap<>();
		for (Option<?> option : declared) {
			if (byPath.putIfAbsent(option.path(), option) != null) {
				throw new IllegalArgumentException("Duplicate option " + option.path());
			}
		}
		return Map.copyOf(byPath);
	}

	private static <T> T readValue(JsonObject root, Option<T> option, Logger logger) {
		JsonElement section = root.get(option.section());
		if (section == null || !section.isJsonObject() || !section.getAsJsonObject().has(option.key())) {
			return option.defaultValue();
		}
		return option.decode(section.getAsJsonObject().get(option.key())).orElseGet(() -> {
			logger.warn("Invalid value for {} in config; using default {}", option.path(), option.defaultValue());
			return option.defaultValue();
		});
	}
}
