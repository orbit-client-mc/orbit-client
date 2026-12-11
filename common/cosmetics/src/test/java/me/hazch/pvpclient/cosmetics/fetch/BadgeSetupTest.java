package me.hazch.pvpclient.cosmetics.fetch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import me.hazch.pvpclient.cosmetics.list.TestKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BadgeSetupTest {

	@TempDir
	Path dir;

	private final String publishedKey = TestKeys.raw(TestKeys.newKey());

	@Test
	void withoutAPublishedAddressThereIsNothingToDownload() {
		BadgeSetup setup = BadgeSetup.choose(false, null, "", Map.of("k1", publishedKey), dir);

		assertThat(setup.source()).isEmpty();
	}

	@Test
	void withoutATrustedKeyNothingIsDownloaded() {
		BadgeSetup setup = BadgeSetup.choose(false, null, "https://example.invalid/v1/", Map.of(), dir);

		assertThat(setup.source()).isEmpty();
	}

	@Test
	void thePublishedListIsDownloadedAndCached() {
		BadgeSetup setup = BadgeSetup.choose(false, null, "https://example.invalid/v1/", Map.of("k1", publishedKey), dir);

		assertThat(setup.source()).get().isInstanceOf(BadgeDownloader.class);
		assertThat(setup.cache()).isPresent();
	}

	@Test
	void anAddressWithoutItsTrailingSlashIsRefused() {
		// Without it the last folder would be dropped from every download, in clients already handed out.
		assertThatThrownBy(() -> BadgeSetup.choose(false, null, "https://example.invalid/v1",
			Map.of("k1", publishedKey), dir)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void inDevelopmentALocalFolderTakesOverWithItsOwnKeyAndNoCache() throws IOException {
		Path dev = devFolder();

		BadgeSetup setup = BadgeSetup.choose(true, dev.toString(), "", Map.of(), dir);

		assertThat(setup.source()).isPresent();
		assertThat(setup.keys().isEmpty()).isFalse();
		assertThat(setup.cache()).isEmpty();
		assertThat(setup.source().orElseThrow().fetch().list()).asString().isEqualTo("the list");
	}

	@Test
	void outsideDevelopmentTheLocalFolderIsIgnored() throws IOException {
		BadgeSetup setup = BadgeSetup.choose(false, devFolder().toString(), "", Map.of(), dir);

		assertThat(setup.source()).isEmpty();
		assertThat(setup.keys().isEmpty()).isTrue();
	}

	@Test
	void aDevelopmentFolderWithoutAKeyLeavesBadgesOff() {
		BadgeSetup setup = BadgeSetup.choose(true, dir.resolve("missing").toString(), "", Map.of(), dir);

		assertThat(setup.source()).isEqualTo(Optional.empty());
	}

	private Path devFolder() throws IOException {
		Path dev = Files.createDirectories(dir.resolve("dev"));
		Files.writeString(dev.resolve(BadgeSetup.DEV_KEY_FILE), TestKeys.raw(TestKeys.newKey()) + "\n");
		Files.writeString(dev.resolve("list.json"), "the list");
		Files.writeString(dev.resolve("list.json.sig"), "the signature");
		return dev;
	}
}
