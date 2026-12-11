package me.hazch.pvpclient.cosmetics;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import me.hazch.pvpclient.cosmetics.fetch.BadgeDownloader;
import me.hazch.pvpclient.cosmetics.fetch.BadgeSetup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A typo in these would only show up as missing badges in clients already handed out. */
class PublishedBadgesTest {

	@TempDir
	Path dir;

	@Test
	void thePublishedAddressAndKeysAreUsable() {
		BadgeSetup setup = BadgeSetup.choose(false, null, PublishedBadges.ADDRESS, PublishedBadges.KEYS, dir);

		assertThat(PublishedBadges.ADDRESS).startsWith("https://").endsWith("/");
		assertThat(setup.source()).get().isInstanceOf(BadgeDownloader.class);
		assertThat(setup.keys().isEmpty()).isFalse();
	}
}
