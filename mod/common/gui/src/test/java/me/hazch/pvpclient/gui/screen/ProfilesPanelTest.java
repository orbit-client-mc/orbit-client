package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import me.hazch.pvpclient.core.config.ConfigStore;
import me.hazch.pvpclient.core.hud.HudLayoutStore;
import me.hazch.pvpclient.core.profile.ProfileStore;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProfilesPanelTest {

	private static final Logger LOGGER = LogManager.getLogger("test");
	private static final int ESCAPE = 1;
	private static final int BACKSPACE = 14;
	private static final int RETURN = 28;
	private static final int NUMPAD_ENTER = 156;
	private static final int RIGHT_SHIFT = 54;
	private static final int OTHER_KEY = 30;

	@TempDir
	Path dir;

	private ProfileStore store;
	private ProfilesPanel panel;

	@BeforeEach
	void open() {
		ConfigStore config = ConfigStore.load(dir.resolve("pvpclient.json"), List.of(), LOGGER);
		HudLayoutStore hud = HudLayoutStore.load(dir.resolve("pvpclient-hud.json"), LOGGER);
		store = ProfileStore.load(dir.resolve("pvpclient-profiles.json"), config, hud, LOGGER);
		panel = new ProfilesPanel(store, new ProfilesPanel.Keys(ESCAPE, RETURN, NUMPAD_ENTER, BACKSPACE));
	}

	private boolean press(char chr, int key) {
		return panel.keyPressed(chr, key, RIGHT_SHIFT);
	}

	private void type(String text) {
		text.chars().forEach(chr -> press((char) chr, OTHER_KEY));
	}

	@Test
	void typingReplacesTheOfferedNameAndEnterCreates() {
		panel.startCreate();
		assertThat(panel.draft()).isEqualTo("Perfil 2");
		assertThat(panel.isDraftSelected()).isTrue();

		type("UHC");
		press('\r', RETURN);

		assertThat(store.names()).containsExactly("Principal", "UHC");
		assertThat(store.active()).isEqualTo("UHC");
		assertThat(panel.mode()).isEqualTo(ProfilesPanel.Mode.LIST);
	}

	@Test
	void theNumberPadEnterCreatesToo() {
		panel.startCreate();

		press('\r', NUMPAD_ENTER);

		assertThat(store.names()).containsExactly("Principal", "Perfil 2");
	}

	@Test
	void backspaceClearsTheSelectedNameThenOneCharacterAtATime() {
		panel.startRename("Principal");
		press('\b', BACKSPACE);
		assertThat(panel.draft()).isEmpty();

		type("ab");
		press('\b', BACKSPACE);

		assertThat(panel.draft()).isEqualTo("a");
	}

	@Test
	void aNameThatCannotBeUsedStaysToBeCorrected() {
		panel.startCreate();
		type("principal");
		panel.confirm();

		assertThat(panel.mode()).isEqualTo(ProfilesPanel.Mode.CREATE);
		assertThat(panel.error()).isEqualTo("Ya hay un perfil con ese nombre.");
		type("2");
		assertThat(panel.error()).isNull();
	}

	@Test
	void theCloseKeyDoesNothingWhileTypingBecauseItMayBeShift() {
		panel.startCreate();

		assertThat(press('\0', RIGHT_SHIFT)).isTrue();
		assertThat(panel.mode()).isEqualTo(ProfilesPanel.Mode.CREATE);
		assertThat(panel.draft()).isEqualTo("Perfil 2");
	}

	@Test
	void escapeLeavesTheNameFirstAndThenTheSheet() {
		panel.startCreate();

		assertThat(press('\0', ESCAPE)).isTrue();
		assertThat(panel.mode()).isEqualTo(ProfilesPanel.Mode.LIST);
		assertThat(press('\0', ESCAPE)).isFalse();
		assertThat(press('\0', RIGHT_SHIFT)).isFalse();
		assertThat(store.names()).containsExactly("Principal");
	}

	@Test
	void namesStopAtTheLongestAllowed() {
		panel.startCreate();
		type("a".repeat(40));

		assertThat(panel.draft()).hasSize(24);
	}

	@Test
	void deletingAsksFirstAndTheLastProfileCannotBeDeleted() {
		panel.askDelete("Principal");
		assertThat(panel.mode()).isEqualTo(ProfilesPanel.Mode.LIST);
		store.create("UHC");

		panel.askDelete("UHC");
		assertThat(panel.target()).isEqualTo("UHC");
		panel.cancel();
		assertThat(store.names()).containsExactly("Principal", "UHC");

		panel.askDelete("UHC");
		panel.confirm();
		assertThat(store.names()).containsExactly("Principal");
	}

	@Test
	void selectingAProfileSwitchesToIt() {
		store.create("UHC");

		panel.select("Principal");

		assertThat(store.active()).isEqualTo("Principal");
		assertThat(panel.error()).isNull();
	}
}
