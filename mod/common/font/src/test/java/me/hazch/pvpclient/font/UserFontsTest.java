package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

import me.hazch.pvpclient.font.download.SfntFile;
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

	@Test
	void readsAFontOfTheFolder() throws IOException {
		Path file = Files.write(folder.resolve("mia.ttf"), SfntFile.bytes());

		assertThat(UserFonts.read(folder, file)).hasValueSatisfying(data -> assertThat(data).isEqualTo(SfntFile.bytes()));
	}

	@Test
	void refusesAFileThatIsNotAFont() throws IOException {
		Path file = Files.writeString(folder.resolve("falsa.ttf"), "<!DOCTYPE html><html></html>");

		assertThat(UserFonts.read(folder, file)).isEmpty();
	}

	@Test
	void refusesAFileTooBigToRead() throws IOException {
		Path file = folder.resolve("enorme.ttf");
		Files.write(file, SfntFile.bytes());
		try (RandomAccessFile grown = new RandomAccessFile(file.toFile(), "rw")) {
			grown.setLength(UserFonts.MAX_BYTES + 1L);
		}

		assertThat(UserFonts.read(folder, file)).isEmpty();
	}

	@Test
	void refusesAFileOutsideTheFolder() throws IOException {
		Path fonts = Files.createDirectory(folder.resolve("fonts"));
		Path outside = Files.write(folder.resolve("fuera.ttf"), SfntFile.bytes());

		assertThat(UserFonts.read(fonts, fonts.resolve("..").resolve("fuera.ttf"))).isEmpty();
		assertThat(UserFonts.read(fonts, outside)).isEmpty();
	}
}
