package me.hazch.pvpclient.font.download;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FontStoreTest {

	private static final byte[] FONT = "font bytes".getBytes(StandardCharsets.UTF_8);
	/** SHA-256 of {@link #FONT}. */
	private static final RemoteFont REMOTE = new RemoteFont("sample", "1.2.3", RemoteFont.sha256Of(FONT));

	@TempDir
	Path folder;

	private final List<Runnable> pending = new ArrayList<>();
	private final List<RemoteFont> asked = new ArrayList<>();
	private byte[] served = FONT;

	private FontStore store() {
		return new FontStore(folder, font -> {
			asked.add(font);
			if (served == null) {
				throw new IOException("offline");
			}
			return served;
		}, pending::add);
	}

	private void runDownloads() {
		pending.forEach(Runnable::run);
		pending.clear();
	}

	@Test
	void asksForAFontItDoesNotHaveAndHasItAfterCollecting() {
		FontStore store = store();

		assertThat(store.load(REMOTE)).isEmpty();
		runDownloads();
		assertThat(store.load(REMOTE)).as("not before the client thread collects it").isEmpty();
		store.collect();

		assertThat(store.load(REMOTE)).hasValue(FONT);
		assertThat(store.arrivals()).isEqualTo(1);
	}

	@Test
	void asksOnlyOnceWhileADownloadIsUnderWay() {
		FontStore store = store();

		store.load(REMOTE);
		store.load(REMOTE);
		runDownloads();

		assertThat(asked).containsExactly(REMOTE);
	}

	@Test
	void readsASavedFontWithoutAsking() throws IOException {
		Files.write(folder.resolve(REMOTE.fileName()), FONT);

		assertThat(store().load(REMOTE)).hasValue(FONT);
		assertThat(pending).isEmpty();
	}

	@Test
	void doesNotUseASavedFileThatIsNotTheExpectedOne() throws IOException {
		Files.write(folder.resolve(REMOTE.fileName()), new byte[] {1, 2, 3});

		assertThat(store().load(REMOTE)).isEqualTo(Optional.empty());
		assertThat(pending).hasSize(1);
	}

	@Test
	void doesNotKeepADownloadThatIsNotTheExpectedFile() {
		served = new byte[] {1, 2, 3};
		FontStore store = store();

		store.load(REMOTE);
		runDownloads();
		store.collect();

		assertThat(folder.resolve(REMOTE.fileName())).doesNotExist();
		assertThat(store.arrivals()).isZero();
	}

	@Test
	void asksAgainAfterAFailureOnlyWhenLoadedAgain() {
		served = null;
		FontStore store = store();

		store.load(REMOTE);
		runDownloads();
		store.collect();
		assertThat(pending).isEmpty();
		assertThat(store.arrivals()).isZero();

		store.load(REMOTE);
		assertThat(pending).hasSize(1);
	}
}
