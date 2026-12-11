package me.hazch.pvpclient.core.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import me.hazch.pvpclient.core.config.ConfigStore;
import me.hazch.pvpclient.core.config.JsonFiles;
import me.hazch.pvpclient.core.hud.HudLayoutStore;
import org.apache.logging.log4j.Logger;

/**
 * The player's profiles: which modules are on, their settings and the HUD layout. The active profile is the live
 * {@code pvpclient.json} and {@code pvpclient-hud.json}, so every change is kept in it as it is made;
 * {@code pvpclient-profiles.json} holds the names and the settings of the other profiles.
 *
 * <ul>
 *   <li>A switch first writes the profiles file, with what is being left and a mark that the target still has to be
 *       applied, and only then the live files. A game closed in between finishes the switch when it starts.</li>
 *   <li>If the profiles file cannot be written, nothing changes.</li>
 *   <li>A corrupt file is moved aside, one with entries that had to be dropped is copied first, and one written by a
 *       newer schema is never touched.</li>
 *   <li>Profiles are unavailable while any of the three files is from a newer schema.</li>
 * </ul>
 */
public final class ProfileStore {

	public static final int SCHEMA = 1;
	public static final int MAX_PROFILES = 12;
	public static final String DEFAULT_NAME = "Principal";

	private static final String NEW_NAME = "Perfil";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path file;
	private final Logger logger;
	private final ConfigStore config;
	private final HudLayoutStore hud;
	private final boolean isAvailable;
	private ProfileSet set;

	private ProfileStore(Path file, Logger logger, ConfigStore config, HudLayoutStore hud, ProfileSet set,
			boolean isAvailable) {
		this.file = file;
		this.logger = logger;
		this.config = config;
		this.hud = hud;
		this.set = set;
		this.isAvailable = isAvailable;
	}

	/** Reads the profiles and finishes a switch that was interrupted. Load it before anything reads the settings. */
	public static ProfileStore load(Path file, ConfigStore config, HudLayoutStore hud, Logger logger) {
		Objects.requireNonNull(file, "file");
		Objects.requireNonNull(config, "config");
		Objects.requireNonNull(hud, "hud");
		Objects.requireNonNull(logger, "logger");
		boolean areLiveFilesWritable = !config.isReadOnly() && !hud.isReadOnly();
		JsonObject root = JsonFiles.readObject(file, logger);
		// A missing file, or a corrupt one that has just been moved aside: the live settings are the only profile.
		if (!Files.exists(file)) {
			return new ProfileStore(file, logger, config, hud, ProfileSet.single(DEFAULT_NAME), areLiveFilesWritable);
		}
		int schema = schemaOf(root);
		if (schema > SCHEMA) {
			logger.warn("{} was written by a newer PvPClient (schema {} > {}); profiles are off and the file is left untouched",
				file, schema, SCHEMA);
			return new ProfileStore(file, logger, config, hud, ProfileSet.single(DEFAULT_NAME), false);
		}
		ProfileJson.Parsed parsed = ProfileJson.decode(root);
		boolean isSafeToRewrite = parsed.isComplete() && schema == SCHEMA
			|| JsonFiles.keepCopy(file, "discarded", logger);
		ProfileStore store = new ProfileStore(file, logger, config, hud, parsed.set(),
			areLiveFilesWritable && isSafeToRewrite);
		if (store.isAvailable && store.set.isApplying()) {
			store.applyPending();
		}
		return store;
	}

	/** False when nothing about profiles can be changed in this session. */
	public boolean isAvailable() {
		return isAvailable;
	}

	public synchronized List<String> names() {
		return set.names();
	}

	public synchronized String active() {
		return set.active();
	}

	public synchronized boolean canCreate() {
		return isAvailable && set.entries().size() < MAX_PROFILES;
	}

	public synchronized boolean canDelete() {
		return isAvailable && set.entries().size() > 1;
	}

	/** A free name to start a new profile with. */
	public synchronized String suggestedName() {
		return ProfileNames.firstFree(NEW_NAME + " " + (set.entries().size() + 1), set.names());
	}

	/**
	 * Why {@code name}, trimmed, cannot be used.
	 *
	 * @param renaming the profile being renamed, whose own name does not count as taken, or null for a new one
	 */
	public synchronized Optional<ProfileNames.Problem> problem(String name, String renaming) {
		List<String> others = set.names().stream().filter(other -> !other.equals(renaming)).toList();
		return ProfileNames.problem(name.strip(), others);
	}

	/** Keeps the live settings in the active profile and loads {@code name}'s. */
	public synchronized boolean switchTo(String name) {
		if (!isAvailable || set.active().equals(name) || set.find(name).isEmpty()) {
			return false;
		}
		if (!commit(set.switchedTo(name, capture()))) {
			return false;
		}
		applyPending();
		return true;
	}

	/** A new profile, a copy of the active one, which becomes the active one. */
	public synchronized boolean create(String name) {
		if (!canCreate() || problem(name, null).isPresent()) {
			return false;
		}
		return commit(set.withCopy(name.strip(), capture()));
	}

	public synchronized boolean rename(String from, String to) {
		if (!isAvailable || set.find(from).isEmpty() || problem(to, from).isPresent()) {
			return false;
		}
		return commit(set.renamed(from, to.strip()));
	}

	/** Deletes a profile; deleting the active one loads its neighbour first. The last one cannot be deleted. */
	public synchronized boolean delete(String name) {
		if (!canDelete() || set.find(name).isEmpty()) {
			return false;
		}
		if (!set.active().equals(name)) {
			return commit(set.without(name));
		}
		List<String> names = set.names();
		int index = names.indexOf(name);
		String neighbour = names.get(index == 0 ? 1 : index - 1);
		// One write, so the deleted profile cannot come back if the game closes halfway.
		if (!commit(set.switchedTo(neighbour, capture()).without(name))) {
			return false;
		}
		applyPending();
		return true;
	}

	private ProfileSnapshot capture() {
		return new ProfileSnapshot(config.snapshot(), hud.snapshot());
	}

	/** Puts the active profile's snapshot in the live files; if they cannot be written it stays pending. */
	private void applyPending() {
		ProfileSnapshot target = set.find(set.active()).map(ProfileSet.Entry::saved).orElse(null);
		if (target == null) {
			commit(set.applied());
			return;
		}
		boolean isConfigSaved = config.replaceAll(target.config());
		boolean isHudSaved = hud.replaceAll(target.hud());
		if (isConfigSaved && isHudSaved) {
			commit(set.applied());
		}
	}

	/** Writes the new state first and only then adopts it. */
	private boolean commit(ProfileSet next) {
		try {
			JsonFiles.writeAtomically(file, GSON.toJson(ProfileJson.encode(next, SCHEMA)));
			set = next;
			return true;
		} catch (IOException e) {
			logger.error("Could not save {}", file, e);
			return false;
		}
	}

	/** The file's schema, or 0 when it does not say. */
	private static int schemaOf(JsonObject root) {
		JsonElement schema = root.get(ProfileJson.SCHEMA_KEY);
		boolean isNumber = schema != null && schema.isJsonPrimitive() && schema.getAsJsonPrimitive().isNumber();
		return isNumber ? schema.getAsInt() : 0;
	}
}
