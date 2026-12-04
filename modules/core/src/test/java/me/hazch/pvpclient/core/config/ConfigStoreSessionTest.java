package me.hazch.pvpclient.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Options set with {@code -Dpvpclient.opt.<section>.<key>=<value>} hold for one run and never reach the file. */
class ConfigStoreSessionTest {

	enum Mode {
		VANILLA, OFF
	}

	private static final Option.Bool ENABLED = Option.bool("hud", "enabled", true);
	private static final Option.Choice<Mode> MODE = Option.choice("pvp", "hitDelay", Mode.class, Mode.VANILLA);
	private static final Option.IntRange SCALE = Option.intRange("hud", "scale", 50, 200, 100);
	private static final List<Option<?>> OPTIONS = List.of(ENABLED, MODE, SCALE);

	@TempDir
	Path dir;

	private ConfigStore load(Map<String, String> session) {
		return ConfigStore.load(dir.resolve("pvpclient.json"), OPTIONS, LogManager.getLogger("test"), session);
	}

	private JsonObject readFile() throws IOException {
		return JsonParser.parseString(Files.readString(dir.resolve("pvpclient.json"))).getAsJsonObject();
	}

	@Test
	void anOverrideWinsOverTheFileForThisRun() throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), "{\"schema\":1,\"hud\":{\"enabled\":true,\"scale\":150}}");

		ConfigStore store = load(Map.of("hud.scale", "75", "hud.enabled", "false"));

		assertThat(store.get(SCALE)).isEqualTo(75);
		assertThat(store.get(ENABLED)).isFalse();
	}

	@Test
	void anOverrideIsNeverWrittenToTheFile() throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), "{\"schema\":1,\"hud\":{\"enabled\":true,\"scale\":150}}");

		ConfigStore store = load(Map.of("hud.scale", "75"));
		store.set(ENABLED, false);

		JsonObject hud = readFile().getAsJsonObject("hud");
		assertThat(hud.get("scale").getAsInt()).as("what the file had").isEqualTo(150);
		assertThat(hud.get("enabled").getAsBoolean()).as("what the player changed").isFalse();
	}

	@Test
	void aChoiceCanBeNamedInAnyCase() {
		ConfigStore store = load(Map.of("pvp.hitDelay", "OFF"));

		assertThat(store.get(MODE)).isEqualTo(Mode.OFF);
	}

	@Test
	void anUnknownOptionAnInvalidValueAndATypoAreIgnored() throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), "{\"schema\":1,\"hud\":{\"scale\":150}}");

		ConfigStore store = load(Map.of("hud.nothing", "1", "hud.scale", "9000", "hud.enabled", "maybe", "pvp.hitDelay", "turbo"));

		assertThat(store.get(SCALE)).isEqualTo(150);
		assertThat(store.get(ENABLED)).isTrue();
		assertThat(store.get(MODE)).isEqualTo(Mode.VANILLA);
		assertThat(store.sessionOverrides()).isEmpty();
	}

	@Test
	void changingAnOptionByHandEndsItsOverride() throws IOException {
		ConfigStore store = load(Map.of("hud.scale", "75"));

		store.set(SCALE, 120);

		assertThat(store.get(SCALE)).isEqualTo(120);
		assertThat(readFile().getAsJsonObject("hud").get("scale").getAsInt()).isEqualTo(120);
		assertThat(store.sessionOverrides()).isEmpty();
	}

	@Test
	void theOverridesInForceAreListedByPath() {
		ConfigStore store = load(Map.of("hud.scale", "75", "pvp.hitDelay", "off", "hud.enabled", "false"));

		assertThat(store.sessionOverrides()).containsExactly("hud.enabled=false", "hud.scale=75", "pvp.hitDelay=off");
	}

	@Test
	void withoutOverridesNothingChanges() {
		ConfigStore store = load(Map.of());

		assertThat(store.get(SCALE)).isEqualTo(100);
		assertThat(store.sessionOverrides()).isEmpty();
	}

	@Test
	void onlyTheOptionPropertiesAreTakenFromTheSystemProperties() {
		Properties properties = new Properties();
		properties.setProperty("pvpclient.opt.visual.shadowReuse", "false");
		properties.setProperty("pvpclient.opt.hud.scale", "75");
		properties.setProperty("pvpclient.bench", "true");
		properties.setProperty("user.language", "es");

		assertThat(ConfigStore.overridesIn(properties)).containsOnly(
			Map.entry("visual.shadowReuse", "false"), Map.entry("hud.scale", "75"));
	}
}
