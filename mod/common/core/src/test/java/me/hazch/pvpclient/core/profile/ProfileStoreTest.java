package me.hazch.pvpclient.core.profile;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.hazch.pvpclient.core.config.ConfigStore;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudLayoutStore;
import me.hazch.pvpclient.core.hud.HudPlacement;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProfileStoreTest {

	private static final Logger LOGGER = LogManager.getLogger("test");
	private static final Option.Bool ENABLED = Option.bool("pvp", "enabled", false);
	private static final Option.IntRange SCALE = Option.intRange("hud", "scale", 50, 200, 100);
	private static final List<Option<?>> OPTIONS = List.of(ENABLED, SCALE);
	private static final HudPlacement DEFAULTS = new HudPlacement(false, HudAnchor.TOP_LEFT, 0, 0, 1.0F);
	private static final HudPlacement MOVED = new HudPlacement(true, HudAnchor.TOP_LEFT, 10, 20, 1.0F);

	@TempDir
	Path dir;

	private ConfigStore config;
	private HudLayoutStore hud;

	/** What a start of the game loads. */
	private ProfileStore start() {
		return start(Map.of());
	}

	private ProfileStore start(Map<String, String> forced) {
		config = ConfigStore.load(dir.resolve("pvpclient.json"), OPTIONS, LOGGER, forced);
		hud = HudLayoutStore.load(dir.resolve("pvpclient-hud.json"), LOGGER);
		return ProfileStore.load(profilesFile(), config, hud, LOGGER);
	}

	private Path profilesFile() {
		return dir.resolve("pvpclient-profiles.json");
	}

	private JsonObject read(String name) throws IOException {
		return JsonParser.parseString(Files.readString(dir.resolve(name))).getAsJsonObject();
	}

	private long filesStartingWith(String prefix) throws IOException {
		try (Stream<Path> files = Files.list(dir)) {
			return files.filter(path -> path.getFileName().toString().startsWith(prefix)).count();
		}
	}

	private void moveElement(HudPlacement placement) {
		hud.put("hud.fps", placement);
		hud.save();
	}

	@Test
	void theLiveSettingsAreTheOnlyProfileAtFirstAndNothingIsWritten() {
		ProfileStore profiles = start();

		assertThat(profiles.names()).containsExactly("Principal");
		assertThat(profiles.active()).isEqualTo("Principal");
		assertThat(profiles.isAvailable()).isTrue();
		assertThat(profilesFile()).doesNotExist();
	}

	@Test
	void aNewProfileStartsAsACopyAndKeepsItsOwnChanges() {
		ProfileStore profiles = start();
		config.set(ENABLED, true);
		moveElement(MOVED);

		assertThat(profiles.create("Duelos")).isTrue();
		assertThat(profiles.active()).isEqualTo("Duelos");
		assertThat(config.get(ENABLED)).isTrue();

		config.set(ENABLED, false);
		config.set(SCALE, 150);
		moveElement(MOVED.hidden());

		assertThat(profiles.switchTo("Principal")).isTrue();
		assertThat(config.get(ENABLED)).isTrue();
		assertThat(config.get(SCALE)).isEqualTo(100);
		assertThat(hud.placement("hud.fps", DEFAULTS)).isEqualTo(MOVED);

		assertThat(profiles.switchTo("Duelos")).isTrue();
		assertThat(config.get(ENABLED)).isFalse();
		assertThat(config.get(SCALE)).isEqualTo(150);
		assertThat(hud.placement("hud.fps", DEFAULTS).visible()).isFalse();
	}

	@Test
	void profilesAndTheActiveOneSurviveARestart() throws IOException {
		ProfileStore profiles = start();
		profiles.create("Duelos");
		config.set(SCALE, 150);
		profiles.switchTo("Principal");

		ProfileStore restarted = start();

		assertThat(restarted.names()).containsExactly("Principal", "Duelos");
		assertThat(restarted.active()).isEqualTo("Principal");
		assertThat(config.get(SCALE)).isEqualTo(100);
		assertThat(read("pvpclient.json").getAsJsonObject("hud").get("scale").getAsInt()).isEqualTo(100);
		restarted.switchTo("Duelos");
		assertThat(config.get(SCALE)).isEqualTo(150);
	}

	@Test
	void aSwitchInterruptedBeforeTheLiveFilesIsFinishedAtStartUp() throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), "{\"schema\":1,\"hud\":{\"scale\":60}}");
		Files.writeString(profilesFile(), """
			{"schema":1,"active":"Duelos","applying":true,"profiles":[
			{"name":"Principal","config":{"hud":{"scale":60}},"hud":{}},
			{"name":"Duelos","config":{"hud":{"scale":180},"pvp":{"enabled":true}},
			"hud":{"hud.fps":{"visible":true,"anchor":"top_left","x":10,"y":20,"scale":1.0}}}]}""");

		ProfileStore profiles = start();

		assertThat(profiles.active()).isEqualTo("Duelos");
		assertThat(config.get(SCALE)).isEqualTo(180);
		assertThat(config.get(ENABLED)).isTrue();
		assertThat(hud.placement("hud.fps", DEFAULTS)).isEqualTo(MOVED);
		JsonObject saved = read("pvpclient-profiles.json");
		assertThat(saved.get("applying").getAsBoolean()).isFalse();
		assertThat(saved.getAsJsonArray("profiles").get(1).getAsJsonObject().has("config")).isFalse();
	}

	@Test
	void settingsOfModulesThatAreNotInstalledGoWithTheirProfile() throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), "{\"schema\":1,\"addon\":{\"key\":7}}");
		ProfileStore profiles = start();
		profiles.create("Duelos");
		profiles.switchTo("Principal");

		assertThat(read("pvpclient.json").getAsJsonObject("addon").get("key").getAsInt()).isEqualTo(7);
	}

	@Test
	void aValueForcedForTheRunIsNeverStoredInAProfile() {
		start().create("Duelos");

		ProfileStore profiles = start(Map.of("hud.scale", "75"));
		profiles.switchTo("Principal");
		assertThat(config.get(SCALE)).isEqualTo(75);

		start();
		assertThat(config.get(SCALE)).isEqualTo(100);
	}

	@Test
	void renamingKeepsTheSettingsAndTheActiveProfile() {
		ProfileStore profiles = start();
		profiles.create("Duelos");

		assertThat(profiles.rename("Duelos", "  UHC ")).isTrue();
		assertThat(profiles.rename("Principal", "uhc")).isFalse();
		assertThat(profiles.rename("Principal", "principal")).isTrue();

		assertThat(start().names()).containsExactly("principal", "UHC");
		assertThat(start().active()).isEqualTo("UHC");
	}

	@Test
	void namesThatAreEmptyLongOddOrTakenAreRefused() {
		ProfileStore profiles = start();

		assertThat(profiles.problem("  ", null)).contains(ProfileNames.Problem.EMPTY);
		assertThat(profiles.problem("a".repeat(25), null)).contains(ProfileNames.Problem.TOO_LONG);
		assertThat(profiles.problem("a§c", null)).contains(ProfileNames.Problem.INVALID);
		assertThat(profiles.problem("PRINCIPAL", null)).contains(ProfileNames.Problem.TAKEN);
		assertThat(profiles.problem("PRINCIPAL", "Principal")).isEmpty();
		assertThat(profiles.create("principal")).isFalse();
		assertThat(profiles.names()).containsExactly("Principal");
	}

	@Test
	void keepsALimitedNumberOfProfiles() {
		ProfileStore profiles = start();
		for (int i = 1; i < ProfileStore.MAX_PROFILES; i++) {
			assertThat(profiles.create(profiles.suggestedName())).isTrue();
		}

		assertThat(profiles.canCreate()).isFalse();
		assertThat(profiles.create("Otro")).isFalse();
	}

	@Test
	void deletingTheActiveProfileLoadsItsNeighbour() {
		ProfileStore profiles = start();
		config.set(SCALE, 60);
		profiles.create("Duelos");
		config.set(SCALE, 180);

		assertThat(profiles.delete("Duelos")).isTrue();

		assertThat(profiles.names()).containsExactly("Principal");
		assertThat(profiles.active()).isEqualTo("Principal");
		assertThat(config.get(SCALE)).isEqualTo(60);
		assertThat(start().names()).containsExactly("Principal");
	}

	@Test
	void deletingAnotherProfileLeavesTheLiveSettingsAndTheLastOneStays() {
		ProfileStore profiles = start();
		profiles.create("Duelos");
		config.set(SCALE, 180);

		assertThat(profiles.delete("Principal")).isTrue();
		assertThat(config.get(SCALE)).isEqualTo(180);
		assertThat(profiles.canDelete()).isFalse();
		assertThat(profiles.delete("Duelos")).isFalse();
		assertThat(profiles.delete("No existe")).isFalse();
	}

	@Test
	void aCorruptFileIsMovedAsideAndTheLiveSettingsStay() throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), "{\"schema\":1,\"hud\":{\"scale\":150}}");
		Files.writeString(profilesFile(), "not json");

		ProfileStore profiles = start();

		assertThat(profiles.names()).containsExactly("Principal");
		assertThat(config.get(SCALE)).isEqualTo(150);
		assertThat(filesStartingWith("pvpclient-profiles.json.corrupt-")).isEqualTo(1);
	}

	@Test
	void aBadEntryIsDroppedAfterCopyingTheFile() throws IOException {
		Files.writeString(profilesFile(), """
			{"schema":1,"active":"Principal","applying":false,"profiles":[
			{"name":"Principal"},{"name":"Sin ajustes"},{"name":"principal","config":{},"hud":{}},7,
			{"name":"Duelos","config":{},"hud":{}}]}""");

		ProfileStore profiles = start();

		assertThat(profiles.names()).containsExactly("Principal", "Duelos");
		assertThat(filesStartingWith("pvpclient-profiles.json.discarded-")).isEqualTo(1);
	}

	@Test
	void anUnknownActiveProfileNeverOverwritesTheLiveSettings() throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), "{\"schema\":1,\"hud\":{\"scale\":150}}");
		Files.writeString(profilesFile(), """
			{"schema":1,"active":"Fantasma","applying":true,"profiles":[
			{"name":"Principal","config":{"hud":{"scale":60}},"hud":{}}]}""");

		ProfileStore profiles = start();

		assertThat(profiles.names()).containsExactly("Principal", "Principal 2");
		assertThat(profiles.active()).isEqualTo("Principal 2");
		assertThat(config.get(SCALE)).isEqualTo(150);
	}

	@Test
	void aFileFromANewerClientIsNeverTouched() throws IOException {
		String newer = "{\"schema\":2,\"anything\":true}";
		Files.writeString(profilesFile(), newer);

		ProfileStore profiles = start();

		assertThat(profiles.isAvailable()).isFalse();
		assertThat(profiles.create("Duelos")).isFalse();
		assertThat(Files.readString(profilesFile())).isEqualTo(newer);
	}

	@Test
	void profilesAreOffWhileTheSettingsAreFromANewerClient() throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), "{\"schema\":99}");

		ProfileStore profiles = start();

		assertThat(profiles.isAvailable()).isFalse();
		assertThat(profiles.create("Duelos")).isFalse();
		assertThat(profilesFile()).doesNotExist();
	}

	@Test
	void aFailedWriteChangesNothing() throws IOException {
		ProfileStore profiles = start();
		profiles.create("Duelos");
		config.set(SCALE, 180);
		Files.delete(profilesFile());
		Files.createDirectories(profilesFile().resolve("in the way"));

		assertThat(profiles.switchTo("Principal")).isFalse();
		assertThat(profiles.create("UHC")).isFalse();

		assertThat(profiles.active()).isEqualTo("Duelos");
		assertThat(profiles.names()).containsExactly("Principal", "Duelos");
		assertThat(config.get(SCALE)).isEqualTo(180);
	}
}
