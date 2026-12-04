package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UserFontsTest {

	@TempDir
	Path folder;

	@Test
	void takesTheFirstFontByNameWhateverTheCase() throws IOException {
		Files.createFile(folder.resolve("zeta.ttf"));
		Files.createFile(folder.resolve("Beta.OTF"));
		Files.createFile(folder.resolve("alfa.txt"));

		assertThat(UserFonts.first(folder)).contains(folder.resolve("Beta.OTF"));
	}

	@Test
	void aFolderNamedLikeAFontIsNotOne() throws IOException {
		Files.createDirectory(folder.resolve("a.ttf"));

		assertThat(UserFonts.first(folder)).isEmpty();
	}

	@Test
	void aMissingFolderHasNoFont() throws IOException {
		assertThat(UserFonts.first(folder.resolve("nada"))).isEmpty();
	}
}
