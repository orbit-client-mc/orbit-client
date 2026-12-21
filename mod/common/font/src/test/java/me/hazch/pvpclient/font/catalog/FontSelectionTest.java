package me.hazch.pvpclient.font.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FontSelectionTest {

	@TempDir
	Path folder;

	@Test
	void startsWithNothingChosen() {
		assertThat(new FontSelection(folder.resolve("selected.json")).id()).isEmpty();
	}

	@Test
	void remembersTheChoiceAcrossSessions() throws IOException {
		Path file = folder.resolve("selected.json");
		new FontSelection(file).save("open-sans");

		assertThat(new FontSelection(file).id()).hasValue("open-sans");
	}

	@Test
	void ignoresAFileWithAnIdThatIsNotASlug() throws IOException {
		Path file = folder.resolve("selected.json");
		Files.writeString(file, "{\"id\":\"../../evil\"}");

		assertThat(new FontSelection(file).id()).isEmpty();
	}

	@Test
	void ignoresWrongTypesAndGarbage() throws IOException {
		Path file = folder.resolve("selected.json");
		for (String content : new String[] {"{\"id\":5}", "{\"id\":[\"a\"]}", "[]", "not json", "{\"id\":null}", ""}) {
			Files.writeString(file, content);

			assertThat(new FontSelection(file).id()).as(content).isEmpty();
		}
	}

	@Test
	void refusesToSaveAnIdThatIsNotASlug() {
		FontSelection selection = new FontSelection(folder.resolve("selected.json"));

		assertThatThrownBy(() -> selection.save("../x")).isInstanceOf(IllegalArgumentException.class);
		assertThat(selection.id()).isEmpty();
	}

	@Test
	void keepsTheChoiceForTheSessionWhenItCannotBeWritten() throws IOException {
		Path blocker = folder.resolve("blocker");
		Files.writeString(blocker, "a file where a folder should be");
		FontSelection selection = new FontSelection(blocker.resolve("selected.json"));

		assertThatThrownBy(() -> selection.save("lora")).isInstanceOf(IOException.class);
		assertThat(selection.id()).hasValue("lora");
	}
}
