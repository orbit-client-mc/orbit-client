package me.hazch.pvpclient.visual.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The pack the player chose survives between sessions, and a file anyone can edit never does harm. */
class PackChoiceFileTest {

	@TempDir
	Path gameDir;

	@Test
	void readsWhatWasWritten() throws IOException {
		PackChoiceFile file = new PackChoiceFile(gameDir);

		file.write("Sildurs Vibrant Shaders v1.29 Extreme.zip");

		assertThat(file.read()).contains("Sildurs Vibrant Shaders v1.29 Extreme.zip");
	}

	@Test
	void keepsNamesWithAccentsAndSpecialCharacters() throws IOException {
		PackChoiceFile file = new PackChoiceFile(gameDir);

		file.write("Ñandú = shaders: v2 #1");

		assertThat(file.read()).contains("Ñandú = shaders: v2 #1");
	}

	@Test
	void hasNoChoiceWhenThereIsNoFile() {
		assertThat(new PackChoiceFile(gameDir).read()).isEmpty();
	}

	@Test
	void forgetsTheChoiceWhenWritingNull() throws IOException {
		PackChoiceFile file = new PackChoiceFile(gameDir);
		file.write("BSL");

		file.write(null);

		assertThat(file.read()).isEmpty();
		assertThat(gameDir.resolve(PackChoiceFile.FILE_NAME)).doesNotExist();
	}

	@Test
	void replacesTheOldChoiceAndLeavesNoTemporaryFile() throws IOException {
		PackChoiceFile file = new PackChoiceFile(gameDir);
		file.write("BSL");

		file.write("Complementary");

		assertThat(file.read()).contains("Complementary");
		try (var files = Files.list(gameDir)) {
			assertThat(files.map(path -> path.getFileName().toString())).containsExactly(PackChoiceFile.FILE_NAME);
		}
	}

	@Test
	void ignoresAFileThatIsTooLarge() throws IOException {
		Files.writeString(gameDir.resolve(PackChoiceFile.FILE_NAME), "shaderPack=" + "a".repeat(PackChoiceFile.MAX_BYTES), StandardCharsets.UTF_8);

		assertThat(new PackChoiceFile(gameDir).read()).isEmpty();
	}

	@Test
	void ignoresANameThatIsBlankOrHasControlCharacters() throws IOException {
		Path path = gameDir.resolve(PackChoiceFile.FILE_NAME);

		Files.writeString(path, "shaderPack=   \n", StandardCharsets.UTF_8);
		assertThat(new PackChoiceFile(gameDir).read()).isEmpty();

		Files.writeString(path, "shaderPack=BSL\\u0007\n", StandardCharsets.UTF_8);
		assertThat(new PackChoiceFile(gameDir).read()).isEmpty();
	}

	@Test
	void ignoresAMalformedUnicodeEscapeWithoutThrowing() throws IOException {
		Files.writeString(gameDir.resolve(PackChoiceFile.FILE_NAME), "shaderPack=\\uZZZZ\n", StandardCharsets.UTF_8);

		assertThat(new PackChoiceFile(gameDir).read()).isEmpty();
	}

	@Test
	void refusesToWriteANameItCouldNotReadBack() {
		PackChoiceFile file = new PackChoiceFile(gameDir);

		assertThatThrownBy(() -> file.write("two\nlines")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> file.write("  ")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> file.write("x".repeat(PackChoiceFile.MAX_NAME_LENGTH + 1))).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void theJavaOptionWinsOverTheSavedChoice() {
		assertThat(PackChoiceFile.startupChoice("BSL", Optional.of("Complementary"))).isEqualTo("BSL");
	}

	@Test
	void startsWithTheSavedChoiceWhenThereIsNoJavaOption() {
		assertThat(PackChoiceFile.startupChoice(null, Optional.of("Complementary"))).isEqualTo("Complementary");
		assertThat(PackChoiceFile.startupChoice("   ", Optional.of("Complementary"))).isEqualTo("Complementary");
	}

	@Test
	void startsWithNoPackWhenThereIsNeitherOption() {
		assertThat(PackChoiceFile.startupChoice(null, Optional.empty())).isNull();
	}

	@Test
	void stripsBlanksAroundTheName() {
		assertThat(PackChoiceFile.validName("  BSL \n")).contains("BSL");
	}
}
