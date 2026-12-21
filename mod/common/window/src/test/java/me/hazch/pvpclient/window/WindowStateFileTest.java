package me.hazch.pvpclient.window;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WindowStateFileTest {

	private static final Logger LOGGER = LogManager.getLogger("test");

	@TempDir
	Path directory;

	@Test
	void readsBackWhatItWrote() {
		Path file = directory.resolve("window.json");
		WindowState state = new WindowState(1600, 900, true);

		WindowStateFile.write(file, state, LOGGER);

		assertThat(WindowStateFile.read(file, LOGGER)).contains(state);
	}

	@Test
	void hasNothingBeforeTheFirstSave() {
		assertThat(WindowStateFile.read(directory.resolve("window.json"), LOGGER)).isEmpty();
	}

	@Test
	void takesAMissingMaximizedAsFramed() throws IOException {
		Path file = write("{\"width\": 1280, \"height\": 720}");

		assertThat(WindowStateFile.read(file, LOGGER)).contains(new WindowState(1280, 720, false));
	}

	@Test
	void ignoresAFileWithoutAUsableSize() throws IOException {
		for (String content : List.of("{}", "{\"width\": 1280}", "{\"width\": \"wide\", \"height\": 720}",
				"{\"width\": {}, \"height\": 720}", "not json", "[1280, 720]")) {
			assertThat(WindowStateFile.read(write(content), LOGGER)).as(content).isEmpty();
		}
	}

	private Path write(String content) throws IOException {
		return Files.writeString(directory.resolve("window.json"), content);
	}
}
