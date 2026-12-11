package me.hazch.pvpclient.core.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** The shape of {@code pvpclient-profiles.json}. */
final class ProfileJson {

	static final String SCHEMA_KEY = "schema";

	private static final String ACTIVE_KEY = "active";
	private static final String APPLYING_KEY = "applying";
	private static final String PROFILES_KEY = "profiles";
	private static final String NAME_KEY = "name";
	private static final String CONFIG_KEY = "config";
	private static final String HUD_KEY = "hud";

	/** @param isComplete false when something in the file had to be left out or made up */
	record Parsed(ProfileSet set, boolean isComplete) {
	}

	private ProfileJson() {
	}

	static JsonObject encode(ProfileSet set, int schema) {
		JsonObject root = new JsonObject();
		root.addProperty(SCHEMA_KEY, schema);
		root.addProperty(ACTIVE_KEY, set.active());
		root.addProperty(APPLYING_KEY, set.isApplying());
		JsonArray profiles = new JsonArray();
		for (ProfileSet.Entry entry : set.entries()) {
			JsonObject profile = new JsonObject();
			profile.addProperty(NAME_KEY, entry.name());
			if (entry.saved() != null) {
				profile.add(CONFIG_KEY, entry.saved().config());
				profile.add(HUD_KEY, entry.saved().hud());
			}
			profiles.add(profile);
		}
		root.add(PROFILES_KEY, profiles);
		return root;
	}

	/**
	 * Reads each profile on its own, so a bad one cannot take the rest with it. When the active one cannot be told, a
	 * new profile takes the live settings, so that no saved one is applied over them.
	 */
	static Parsed decode(JsonObject root) {
		String active = text(root.get(ACTIVE_KEY)).orElse(null);
		boolean isApplying = flag(root.get(APPLYING_KEY));
		List<ProfileSet.Entry> entries = new ArrayList<>();
		boolean isComplete = true;
		JsonElement listed = root.get(PROFILES_KEY);
		if (listed != null && listed.isJsonArray()) {
			for (JsonElement element : listed.getAsJsonArray()) {
				Optional<ProfileSet.Entry> entry = decodeEntry(element, names(entries), active, isApplying);
				entry.ifPresent(entries::add);
				isComplete &= entry.isPresent();
			}
		} else {
			isComplete = false;
		}
		if (entries.stream().noneMatch(entry -> entry.name().equals(active))) {
			String name = ProfileNames.firstFree(ProfileStore.DEFAULT_NAME, names(entries));
			entries.add(new ProfileSet.Entry(name, null));
			return new Parsed(new ProfileSet(entries, name, false), false);
		}
		return new Parsed(new ProfileSet(entries, active, isApplying), isComplete);
	}

	private static Optional<ProfileSet.Entry> decodeEntry(JsonElement element, List<String> before, String active,
			boolean isApplying) {
		if (!element.isJsonObject()) {
			return Optional.empty();
		}
		JsonObject profile = element.getAsJsonObject();
		String name = text(profile.get(NAME_KEY)).orElse(null);
		if (name == null || ProfileNames.problem(name, before).isPresent()) {
			return Optional.empty();
		}
		JsonElement config = profile.get(CONFIG_KEY);
		JsonElement hud = profile.get(HUD_KEY);
		boolean hasSnapshot = config != null && config.isJsonObject() && hud != null && hud.isJsonObject();
		boolean isActive = name.equals(active);
		if (!hasSnapshot) {
			// Only the active profile can be without one: its settings are the live files.
			return isActive ? Optional.of(new ProfileSet.Entry(name, null)) : Optional.empty();
		}
		ProfileSnapshot saved = isActive && !isApplying ? null
			: new ProfileSnapshot(config.getAsJsonObject(), hud.getAsJsonObject());
		return Optional.of(new ProfileSet.Entry(name, saved));
	}

	private static List<String> names(List<ProfileSet.Entry> entries) {
		return entries.stream().map(ProfileSet.Entry::name).toList();
	}

	private static Optional<String> text(JsonElement element) {
		return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
			? Optional.of(element.getAsString())
			: Optional.empty();
	}

	private static boolean flag(JsonElement element) {
		return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()
			&& element.getAsBoolean();
	}
}
