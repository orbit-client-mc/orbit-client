package me.hazch.pvpclient.core.hud;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HudLayoutStoreTest {

	private static final Logger LOGGER = LogManager.getLogger("test");
	private static final HudPlacement DEFAULTS = HudPlacement.at(HudAnchor.TOP_LEFT, 4, 4);

	@TempDir
	Path dir;

	private Path file() {
		return dir.resolve("pvpclient-hud.json");
	}

	@Test
	void missingFileGivesDefaults() {
		HudLayoutStore store = HudLayoutStore.load(file(), LOGGER);

		assertThat(store.placement("hud.fps", DEFAULTS)).isEqualTo(DEFAULTS);
	}

	@Test
	void savedPlacementsLoadBack() {
		HudLayoutStore store = HudLayoutStore.load(file(), LOGGER);
		HudPlacement moved = new HudPlacement(false, HudAnchor.BOTTOM_RIGHT, -8, -12, 1.5F);
		store.put("hud.fps", moved);
		store.save();

		assertThat(HudLayoutStore.load(file(), LOGGER).placement("hud.fps", DEFAULTS)).isEqualTo(moved);
	}

	@Test
	void keepsEntriesOfElementsThatAreNotInstalled() throws IOException {
		write("{\"schema\":1,\"elements\":{\"other.mod\":{\"visible\":true,\"anchor\":\"center\",\"x\":1,\"y\":2,\"scale\":1.0}}}");
		HudLayoutStore store = HudLayoutStore.load(file(), LOGGER);
		store.put("hud.fps", DEFAULTS);
		store.save();

		assertThat(Files.readString(file())).contains("other.mod").contains("hud.fps");
	}

	@Test
	void dropsInvalidEntriesAndKeepsValidOnes() throws IOException {
		write("{\"schema\":1,\"elements\":{"
			+ "\"a\":{\"visible\":true,\"anchor\":\"nowhere\",\"x\":1,\"y\":2,\"scale\":1.0},"
			+ "\"b\":{\"visible\":true,\"anchor\":\"top_left\",\"x\":\"far\",\"y\":2,\"scale\":1.0},"
			+ "\"c\":\"nope\","
			+ "\"d\":{\"visible\":true,\"anchor\":\"top_right\",\"x\":-3,\"y\":5,\"scale\":2.0}}}");

		HudLayoutStore store = HudLayoutStore.load(file(), LOGGER);

		assertThat(store.placement("a", DEFAULTS)).isEqualTo(DEFAULTS);
		assertThat(store.placement("b", DEFAULTS)).isEqualTo(DEFAULTS);
		assertThat(store.placement("c", DEFAULTS)).isEqualTo(DEFAULTS);
		assertThat(store.placement("d", DEFAULTS)).isEqualTo(new HudPlacement(true, HudAnchor.TOP_RIGHT, -3, 5, 2.0F));
	}

	@Test
	void corruptFileIsBackedUpAndReplacedWithDefaults() throws IOException {
		write("{not json");

		HudLayoutStore store = HudLayoutStore.load(file(), LOGGER);

		assertThat(store.placement("hud.fps", DEFAULTS)).isEqualTo(DEFAULTS);
		try (var files = Files.list(dir)) {
			assertThat(files.map(p -> p.getFileName().toString())).anyMatch(name -> name.startsWith("pvpclient-hud.json.corrupt-"));
		}
	}

	@Test
	void neverOverwritesAFileFromANewerSchema() throws IOException {
		String newer = "{\"schema\":99,\"elements\":{}}";
		write(newer);
		HudLayoutStore store = HudLayoutStore.load(file(), LOGGER);
		store.put("hud.fps", DEFAULTS);
		store.save();

		assertThat(Files.readString(file())).isEqualTo(newer);
	}

	@Test
	void clearReturnsEverythingToDefaults() {
		HudLayoutStore store = HudLayoutStore.load(file(), LOGGER);
		store.put("hud.fps", DEFAULTS.hidden());
		store.clear();

		assertThat(store.placement("hud.fps", DEFAULTS)).isEqualTo(DEFAULTS);
	}

	@Test
	void nonNumericSchemaAndNonBooleanVisibilityDoNotBreakLoading() throws IOException {
		write("{\"schema\":\"one\",\"elements\":{\"a\":{\"visible\":\"yes\",\"anchor\":\"center\",\"x\":1,\"y\":2,\"scale\":1.0}}}");

		HudLayoutStore store = HudLayoutStore.load(file(), LOGGER);

		assertThat(store.placement("a", DEFAULTS)).isEqualTo(DEFAULTS);
	}

	private void write(String json) throws IOException {
		Files.writeString(file(), json, StandardCharsets.UTF_8);
	}
}
