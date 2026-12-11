package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CapeFolderTest {

	@TempDir
	Path dir;

	@Test
	void anImageFromALinkComesBeforeThePlayersOwnFiles() throws IOException {
		Files.write(dir.resolve("-first.png"), new byte[] {1});

		CapeFolder.saveLinked(dir, new byte[] {2}, "gif");

		assertThat(CapeFolder.chosen(dir)).contains(dir.resolve("0-enlace.gif"));
		assertThat(CapeFolder.linked(dir)).contains(dir.resolve("0-enlace.gif"));
	}

	@Test
	void aSavedImageCountsEvenIfTheOneBeforeCannotBeRemoved() throws IOException {
		// A folder with something in it under the other name cannot be removed.
		Path stuck = Files.createDirectory(dir.resolve("0-enlace.png"));
		Files.write(stuck.resolve("inside"), new byte[] {1});

		CapeFolder.saveLinked(dir, new byte[] {2}, "gif");

		assertThat(CapeFolder.linked(dir)).contains(dir.resolve("0-enlace.gif"));
	}

	@Test
	void aNewLinkReplacesTheLastOneAndNothingElse() throws IOException {
		Path own = Files.write(dir.resolve("mine.png"), new byte[] {1});
		CapeFolder.saveLinked(dir, new byte[] {2}, "gif");

		CapeFolder.saveLinked(dir, new byte[] {3}, "png");

		try (var files = Files.list(dir)) {
			assertThat(files).containsExactlyInAnyOrder(own, dir.resolve("0-enlace.png"));
		}
		assertThat(Files.readAllBytes(dir.resolve("0-enlace.png"))).containsExactly(3);
	}

	@Test
	void removingTheLinkedImageGoesBackToThePlayersOwn() throws IOException {
		Path own = Files.write(dir.resolve("mine.png"), new byte[] {1});
		CapeFolder.saveLinked(dir, new byte[] {2}, "jpg");

		CapeFolder.removeLinked(dir);

		assertThat(CapeFolder.linked(dir)).isEmpty();
		assertThat(CapeFolder.chosen(dir)).contains(own);
	}

	@Test
	void ofTwoLeftBehindTheNewerOneCounts() throws IOException {
		Path older = Files.write(dir.resolve("0-enlace.gif"), new byte[] {1});
		Path newer = Files.write(dir.resolve("0-enlace.png"), new byte[] {2});
		Files.setLastModifiedTime(older, FileTime.fromMillis(1_000));
		Files.setLastModifiedTime(newer, FileTime.fromMillis(2_000));

		assertThat(CapeFolder.linked(dir)).contains(newer);
	}

	@Test
	void onlyTheExtensionsACapeCanHaveAreSaved() {
		assertThatThrownBy(() -> CapeFolder.saveLinked(dir, new byte[] {1}, "exe"))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CapeFolder.saveLinked(dir, new byte[] {1}, "../x.png"))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void aMissingFolderHasNothingInIt() {
		assertThat(CapeFolder.chosen(dir.resolve("missing"))).isEmpty();
		assertThat(CapeFolder.linked(dir.resolve("missing"))).isEmpty();
	}
}
