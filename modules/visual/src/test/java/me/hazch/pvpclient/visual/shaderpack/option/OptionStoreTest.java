package me.hazch.pvpclient.visual.shaderpack.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OptionStoreTest {

	private static final List<ShaderOption> OPTIONS = OptionParser.parse("#define QUALITY 2 // [1 2 3]\n");

	@TempDir
	Path folder;

	@Test
	void nothingSavedGivesTheDefaults() throws IOException {
		assertThat(OptionStore.load(folder, "MyPack", OPTIONS)).isEqualTo(OptionValues.empty());
	}

	@Test
	void savedChoicesAreReadBack() throws IOException {
		OptionValues chosen = OptionValues.empty().with("QUALITY", "3");
		OptionStore.save(folder, "MyPack", chosen);
		assertThat(OptionStore.load(folder, "MyPack", OPTIONS)).isEqualTo(chosen);
		assertThat(Files.readString(folder.resolve("MyPack.txt"), StandardCharsets.UTF_8)).isEqualTo("QUALITY=3\n");
	}

	@Test
	void eachPackHasItsOwnFile() throws IOException {
		OptionStore.save(folder, "A", OptionValues.empty().with("QUALITY", "1"));
		OptionStore.save(folder, "B.zip", OptionValues.empty().with("QUALITY", "3"));
		assertThat(OptionStore.load(folder, "A", OPTIONS).overrides()).containsEntry("QUALITY", "1");
		assertThat(OptionStore.load(folder, "B.zip", OPTIONS).overrides()).containsEntry("QUALITY", "3");
	}

	@Test
	void savingReplacesThePreviousFileWithoutLeavingTemporaryOnes() throws IOException {
		OptionStore.save(folder, "A", OptionValues.empty().with("QUALITY", "1"));
		OptionStore.save(folder, "A", OptionValues.empty().with("QUALITY", "3"));
		assertThat(OptionStore.load(folder, "A", OPTIONS).overrides()).containsEntry("QUALITY", "3");
		try (var files = Files.list(folder)) {
			assertThat(files.map(path -> path.getFileName().toString())).containsExactly("A.txt");
		}
	}

	@Test
	void aColonInAPackNameIsEncodedNotRefused() throws IOException {
		OptionStore.save(folder, "a:b.zip", OptionValues.empty().with("QUALITY", "3"));
		assertThat(OptionStore.load(folder, "a:b.zip", OPTIONS).overrides()).containsEntry("QUALITY", "3");
		assertThat(folder.resolve("a%3Ab.zip.txt")).exists();
		// A name that already contains the encoding does not collide with the one it resembles.
		assertThat(OptionStore.load(folder, "a%3Ab.zip", OPTIONS)).isEqualTo(OptionValues.empty());
	}

	@Test
	void aFileWithABomOrBrokenBytesStillLoadsTheGoodLines() throws IOException {
		byte[] bytes = "﻿QUALITY=3\nQUALITY\u0000=junk\n".getBytes(StandardCharsets.UTF_8);
		byte[] withBadByte = new byte[bytes.length + 1];
		System.arraycopy(bytes, 0, withBadByte, 0, bytes.length);
		withBadByte[bytes.length] = (byte) 0xFF;
		Files.write(folder.resolve("A.txt"), withBadByte);
		assertThat(OptionStore.load(folder, "A", OPTIONS).overrides()).containsEntry("QUALITY", "3");
	}

	@Test
	void anAbsurdlyBigFileIsRefusedNotRead() throws IOException {
		Files.write(folder.resolve("A.txt"), new byte[2 * 1024 * 1024]);
		assertThatThrownBy(() -> OptionStore.load(folder, "A", OPTIONS))
			.isInstanceOf(IOException.class).hasMessageContaining("too big");
	}

	@Test
	void aPackNameThatIsAPathIsRefused() {
		assertThatThrownBy(() -> OptionStore.save(folder, "../evil", OptionValues.empty()))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> OptionStore.load(folder, "a/b", OPTIONS))
			.isInstanceOf(IllegalArgumentException.class);
	}
}
