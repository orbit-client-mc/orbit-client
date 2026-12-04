package me.hazch.pvpclient.performance.pack;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackFolderWatchTest {

	private static final long STEP = PackFolderWatch.INTERVAL_NANOS;

	@TempDir
	Path folder;

	@Test
	void anUnchangedFolderReportsNothing() {
		PackFolderWatch watch = new PackFolderWatch(folder.toFile(), 0);
		assertThat(watch.poll(STEP)).isFalse();
		assertThat(watch.poll(2 * STEP)).isFalse();
	}

	@Test
	void aNewPackIsReportedOnceItStopsChanging() throws IOException {
		PackFolderWatch watch = new PackFolderWatch(folder.toFile(), 0);
		Path pack = Files.write(folder.resolve("new.zip"), new byte[] {1});
		assertThat(watch.poll(STEP)).as("just appeared, may still be copying").isFalse();
		Files.write(pack, new byte[] {1, 2, 3});
		assertThat(watch.poll(2 * STEP)).as("grew since the last look").isFalse();
		assertThat(watch.poll(3 * STEP)).as("settled").isTrue();
		assertThat(watch.poll(4 * STEP)).as("already reported").isFalse();
	}

	@Test
	void aDeletedPackIsReported() throws IOException {
		Path pack = Files.write(folder.resolve("old.zip"), new byte[] {1});
		PackFolderWatch watch = new PackFolderWatch(folder.toFile(), 0);
		Files.delete(pack);
		assertThat(watch.poll(STEP)).isFalse();
		assertThat(watch.poll(2 * STEP)).isTrue();
	}

	@Test
	void theFolderIsNotListedBeforeTheInterval() throws IOException {
		PackFolderWatch watch = new PackFolderWatch(folder.toFile(), 0);
		Files.write(folder.resolve("new.zip"), new byte[] {1});
		assertThat(watch.poll(STEP / 2)).isFalse();
		assertThat(watch.poll(STEP)).isFalse();
		assertThat(watch.poll(STEP + STEP / 2)).as("one interval after the last look").isFalse();
		assertThat(watch.poll(2 * STEP)).isTrue();
	}

	@Test
	void aMissingFolderListsAsEmpty() {
		assertThat(PackFolderWatch.listing(folder.resolve("missing").toFile())).isEmpty();
	}
}
