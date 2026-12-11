package me.hazch.pvpclient.cosmetics.fetch;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import me.hazch.pvpclient.cosmetics.list.TestKeys;
import org.junit.jupiter.api.Test;

class BadgeUpdaterTest {

	private final KeyPair key = TestKeys.newKey();
	private final BadgeStore store = new BadgeStore(TestKeys.readerTrusting("k1", key), Optional.empty());
	private final List<String> warnings = new ArrayList<>();

	@Test
	void aGoodDownloadSucceeds() {
		byte[] list = "{\"format\":1,\"sequence\":1,\"entries\":[]}".getBytes(StandardCharsets.UTF_8);
		BadgeUpdater updater = updater(() -> new SignedList(list, TestKeys.signatures("k1", key, list)));

		assertThat(updater.getAsBoolean()).isTrue();
		assertThat(warnings).isEmpty();
	}

	@Test
	void theSameFailureIsReportedOnlyOnce() {
		BadgeUpdater updater = updater(() -> {
			throw new IOException("offline");
		});

		assertThat(updater.getAsBoolean()).isFalse();
		assertThat(updater.getAsBoolean()).isFalse();

		assertThat(warnings).hasSize(1);
	}

	@Test
	void aRejectedListAndAnUnexpectedErrorFailWithoutThrowing() {
		byte[] bytes = "{}".getBytes(StandardCharsets.UTF_8);

		assertThat(updater(() -> new SignedList(bytes, bytes)).getAsBoolean()).isFalse();
		assertThat(updater(() -> {
			throw new IllegalStateException("bug");
		}).getAsBoolean()).isFalse();
		assertThat(warnings).hasSize(2);
	}

	private BadgeUpdater updater(BadgeSource source) {
		return new BadgeUpdater(source, store, warnings::add);
	}
}
