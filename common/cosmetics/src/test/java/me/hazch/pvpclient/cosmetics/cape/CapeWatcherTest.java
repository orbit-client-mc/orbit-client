package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CapeWatcherTest {

	@TempDir
	Path dir;

	private long now;
	private CapeFraming framing = CapeFraming.CENTERED;
	private final Deque<Runnable> background = new ArrayDeque<>();

	private CapeWatcher watcher() {
		return new CapeWatcher(dir, background::add, () -> now);
	}

	/** One tick a second later, with the work it started done before the next one picks the result up. */
	private Optional<CapeUpdate> second(CapeWatcher watcher, boolean enabled) {
		now += 1000;
		Optional<CapeUpdate> first = watcher.tick(enabled, framing);
		while (!background.isEmpty()) {
			background.remove().run();
		}
		return first.isPresent() ? first : watcher.tick(enabled, framing);
	}

	@Test
	void anEmptyFolderChangesNothing() {
		assertThat(second(watcher(), true)).isEmpty();
	}

	@Test
	void anImagePutInTheFolderIsLoadedOnce() throws IOException {
		CapeWatcher watcher = watcher();
		picture("cape.png", Color.RED);

		assertThat(second(watcher, true)).get().isInstanceOf(CapeUpdate.Loaded.class);
		assertThat(second(watcher, true)).isEmpty();
	}

	@Test
	void theFolderIsLookedAtNoMoreThanOnceASecond() {
		CapeWatcher watcher = watcher();

		watcher.tick(true, framing);
		background.remove().run();
		now += 999;
		watcher.tick(true, framing);
		assertThat(background).isEmpty();
		now += 1;
		watcher.tick(true, framing);

		assertThat(background).hasSize(1);
	}

	@Test
	void theFirstImageByNameIsUsedAndOtherFilesAreIgnored() throws IOException {
		Files.writeString(dir.resolve("a-notes.txt"), "hello");
		picture("c.png", Color.BLUE);
		picture("B.PNG", Color.RED);

		CapeUpdate.Loaded loaded = (CapeUpdate.Loaded) second(watcher(), true).orElseThrow();

		assertThat(loaded.image().frames().getFirst().getRGB(2, 2)).isEqualTo(Color.RED.getRGB());
	}

	@Test
	void aChangedImageIsLoadedAgain() throws IOException {
		CapeWatcher watcher = watcher();
		Path file = picture("cape.png", Color.RED);
		second(watcher, true);

		picture("cape.png", Color.BLUE);
		Files.setLastModifiedTime(file, FileTime.fromMillis(123_000));

		assertThat(second(watcher, true)).get().isInstanceOf(CapeUpdate.Loaded.class);
	}

	@Test
	void aNewFramingIsAppliedWithoutWaitingForTheNextLook() throws IOException {
		CapeWatcher watcher = watcher();
		picture("cape.png", Color.RED);
		second(watcher, true);

		framing = framing.zoomedTo(200);
		watcher.tick(true, framing);

		assertThat(background).hasSize(1);
		background.remove().run();
		assertThat(watcher.tick(true, framing)).get().isInstanceOf(CapeUpdate.Loaded.class);
	}

	@Test
	void theImageFromALinkIsTheOneLoaded() throws IOException {
		picture("-mine.png", Color.RED);
		Path linked = picture("0-enlace.png", Color.BLUE);

		CapeUpdate.Loaded loaded = (CapeUpdate.Loaded) second(watcher(), true).orElseThrow();

		assertThat(linked).exists();
		assertThat(loaded.image().frames().getFirst().getRGB(2, 2)).isEqualTo(Color.BLUE.getRGB());
	}

	@Test
	void saysWhichFileTheCapeIsMadeFrom() throws IOException {
		CapeWatcher watcher = watcher();
		assertThat(watcher.source()).isEmpty();
		Path file = picture("cape.png", Color.RED);

		second(watcher, true);

		assertThat(watcher.source()).map(CapeSource::file).contains(file);
		Files.delete(file);
		second(watcher, true);
		assertThat(watcher.source()).isEmpty();
	}

	@Test
	void removingTheImageClearsTheCape() throws IOException {
		CapeWatcher watcher = watcher();
		Path file = picture("cape.png", Color.RED);
		second(watcher, true);

		Files.delete(file);

		assertThat(second(watcher, true)).get().isInstanceOf(CapeUpdate.Cleared.class);
		assertThat(second(watcher, true)).isEmpty();
	}

	@Test
	void turningItOffClearsTheCapeAndTurningItOnLoadsItAgain() throws IOException {
		CapeWatcher watcher = watcher();
		picture("cape.png", Color.RED);
		second(watcher, true);

		assertThat(second(watcher, false)).get().isInstanceOf(CapeUpdate.Cleared.class);
		assertThat(second(watcher, false)).isEmpty();
		assertThat(second(watcher, true)).get().isInstanceOf(CapeUpdate.Loaded.class);
	}

	@Test
	void whatFinishesAfterItWasTurnedOffIsThrownAway() throws IOException {
		CapeWatcher watcher = watcher();
		picture("cape.png", Color.RED);
		now += 1000;
		watcher.tick(true, framing);
		watcher.tick(false, framing);

		background.remove().run();

		assertThat(watcher.tick(false, framing)).isEmpty();
	}

	@Test
	void aBadFileIsReportedOnceWithItsName() throws IOException {
		CapeWatcher watcher = watcher();
		Files.writeString(dir.resolve("cape.png"), "not a picture");

		CapeUpdate.Failed failed = (CapeUpdate.Failed) second(watcher, true).orElseThrow();

		assertThat(failed.fileName()).isEqualTo("cape.png");
		assertThat(failed.reason()).isNotBlank();
		assertThat(second(watcher, true)).isEmpty();
	}

	@Test
	void aMissingFolderIsTheSameAsAnEmptyOne() {
		CapeWatcher watcher = new CapeWatcher(dir.resolve("missing"), background::add, () -> now);

		assertThat(second(watcher, true)).isEmpty();
	}

	private Path picture(String name, Color colour) throws IOException {
		return TestImages.write(dir.resolve(name), TestImages.solid(10, 16, colour), "png");
	}
}
