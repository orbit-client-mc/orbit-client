package me.hazch.pvpclient.apollo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import me.hazch.pvpclient.core.config.JsonFiles;
import org.apache.logging.log4j.Logger;

/**
 * The servers where the player turned Apollo on, in {@code pvpclient-apollo.json}; this list is all Apollo keeps.
 * Elsewhere the client announces nothing. A file from a newer client enables nothing and is left as it is.
 */
public final class ApolloServers {

	public static final int SCHEMA = 1;
	public static final int MAX = 50;
	public static final long MAX_FILE_BYTES = 64 * 1024;
	/** Waypoint context names of servers start like this; singleplayer worlds cannot be listed. */
	private static final String SERVER_PREFIX = "mp:";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path file;
	private final Logger logger;
	private final boolean readOnly;
	private final Set<String> servers;

	private ApolloServers(Path file, Logger logger, Set<String> servers, boolean readOnly) {
		this.file = file;
		this.logger = logger;
		this.servers = servers;
		this.readOnly = readOnly;
	}

	public static ApolloServers load(Path file, Logger logger) {
		if (isTooBig(file)) {
			logger.warn("{} is too big to be a list of servers; Apollo stays off and the file untouched", file);
			return new ApolloServers(file, logger, new LinkedHashSet<>(), true);
		}
		JsonObject root = JsonFiles.readObject(file, logger);
		JsonElement schema = root.get("schema");
		if (schema instanceof JsonPrimitive number && number.isNumber() && number.getAsDouble() > SCHEMA) {
			logger.warn("{} was written by a newer PvPClient; Apollo stays off and the file untouched", file);
			return new ApolloServers(file, logger, new LinkedHashSet<>(), true);
		}
		Set<String> servers = new LinkedHashSet<>();
		if (root.get("servers") instanceof JsonArray listed) {
			for (JsonElement entry : listed) {
				if (servers.size() < MAX && entry instanceof JsonPrimitive text && text.isString()
						&& text.getAsString().startsWith(SERVER_PREFIX)) {
					servers.add(text.getAsString());
				}
			}
		}
		return new ApolloServers(file, logger, servers, false);
	}

	private static boolean isTooBig(Path file) {
		try {
			return Files.isRegularFile(file) && Files.size(file) > MAX_FILE_BYTES;
		} catch (IOException e) {
			return true;
		}
	}

	public boolean contains(String context) {
		return servers.contains(context);
	}

	/**
	 * A server is only added once that is saved; it is removed even when saving fails, so turning Apollo off
	 * always works.
	 *
	 * @return false when the change was not saved
	 */
	public boolean set(String context, boolean enabled) {
		if (readOnly || !context.startsWith(SERVER_PREFIX)
				|| enabled && !servers.contains(context) && servers.size() >= MAX) {
			return false;
		}
		Set<String> next = new LinkedHashSet<>(servers);
		if (enabled) {
			next.add(context);
		} else {
			next.remove(context);
			servers.remove(context);
		}
		JsonObject root = new JsonObject();
		root.addProperty("schema", SCHEMA);
		JsonArray listed = new JsonArray();
		next.forEach(listed::add);
		root.add("servers", listed);
		try {
			JsonFiles.writeAtomically(file, GSON.toJson(root));
			if (enabled) {
				servers.add(context);
			}
			return true;
		} catch (IOException e) {
			logger.error("Could not save {}", file, e);
			return false;
		}
	}
}
