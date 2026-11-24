package me.hazch.pvpclient.core.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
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
 */
public final class ConfigStore {

	public static final int SCHEMA = 1;

	private static final String SCHEMA_KEY = "schema";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final DateTimeFormatter BACKUP_SUFFIX = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private final Path file;
	private final Logger logger;
	private final Map<String, Option<?>> options;
	private final boolean readOnly;
	private volatile JsonObject stored;
	/** Keyed by option instance (identity): {@link #get} runs every frame and must not build path strings. */
	private volatile Map<Option<?>, Object> values;

	private ConfigStore(Path file, Logger logger, Map<String, Option<?>> options, JsonObject stored, Map<Option<?>, Object> values, boolean readOnly) {
		this.file = file;
		this.logger = logger;
		this.options = options;
		this.stored = stored;
		this.values = values;
		this.readOnly = readOnly;
	}

	public static ConfigStore load(Path file, Collection<Option<?>> declared, Logger logger) {
		Objects.requireNonNull(file, "file");
		Objects.requireNonNull(logger, "logger");
		Map<String, Option<?>> options = index(declared);

		JsonObject root = readRoot(file, logger);
		int schema = root.has(SCHEMA_KEY) && root.get(SCHEMA_KEY).isJsonPrimitive() ? root.get(SCHEMA_KEY).getAsInt() : SCHEMA;
		boolean newer = schema > SCHEMA;
		if (newer) {
			logger.warn("{} was written by a newer PvPClient (schema {} > {}); using defaults and leaving the file untouched", file, schema, SCHEMA);
		}

		Map<Option<?>, Object> values = new IdentityHashMap<>();
		for (Option<?> option : options.values()) {
			values.put(option, newer ? option.defaultValue() : readValue(root, option, logger));
		}

		ConfigStore store = new ConfigStore(file, logger, options, newer ? new JsonObject() : root,
			Collections.unmodifiableMap(values), newer);
		store.save();
		return store;
	}

	public <T> T get(Option<T> option) {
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
		save();
	}

	private synchronized void save() {
		if (readOnly) {
			return;
		}
		JsonObject root = stored.deepCopy();
		root.addProperty(SCHEMA_KEY, SCHEMA);
		for (Option<?> option : options.values()) {
			JsonObject section = root.has(option.section()) && root.get(option.section()).isJsonObject()
				? root.getAsJsonObject(option.section())
				: new JsonObject();
			section.add(option.key(), encodeCurrent(option));
			root.add(option.section(), section);
		}
		try {
			writeAtomically(file, GSON.toJson(root));
			stored = root;
		} catch (IOException e) {
			logger.error("Could not save {}", file, e);
		}
	}

	private <T> JsonElement encodeCurrent(Option<T> option) {
		return option.encode(get(option));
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

	private static JsonObject readRoot(Path file, Logger logger) {
		if (!Files.exists(file)) {
			return new JsonObject();
		}
		try {
			JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
			if (parsed.isJsonObject()) {
				return parsed.getAsJsonObject();
			}
			throw new JsonParseException("Top level is not an object");
		} catch (IOException | JsonParseException | IllegalStateException e) {
			backUpCorrupt(file, logger, e);
			return new JsonObject();
		}
	}

	private static void backUpCorrupt(Path file, Logger logger, Exception cause) {
		Path backup = file.resolveSibling(file.getFileName() + ".corrupt-" + LocalDateTime.now().format(BACKUP_SUFFIX));
		try {
			Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
			logger.error("{} is unreadable; moved it to {} and using defaults", file, backup.getFileName(), cause);
		} catch (IOException e) {
			logger.error("{} is unreadable and could not be backed up; using defaults", file, e);
		}
	}

	private static void writeAtomically(Path file, String content) throws IOException {
		Path parent = file.toAbsolutePath().getParent();
		Files.createDirectories(parent);
		Path temp = Files.createTempFile(parent, file.getFileName().toString(), ".tmp");
		try {
			Files.writeString(temp, content, StandardCharsets.UTF_8);
			try {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}
}
