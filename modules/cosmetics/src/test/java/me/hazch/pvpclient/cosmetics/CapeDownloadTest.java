package me.hazch.pvpclient.cosmetics;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import me.hazch.pvpclient.cosmetics.cape.CapeFolder;
import me.hazch.pvpclient.cosmetics.cape.CapeRejectedException;
import me.hazch.pvpclient.cosmetics.cape.link.LinkedImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CapeDownloadTest {

	@TempDir
	Path dir;

	private final Map<String, byte[]> sites = new HashMap<>();
	/** Downloads wait here until the test lets them go. */
	private final List<Runnable> waiting = new ArrayList<>();
	private long now = 1_000;

	@Test
	void anImageThatArrivesIsSavedAndAnnouncedOnce() throws IOException {
		sites.put("a", new byte[] {1});
		CapeDownload download = download();

		download.start("a");
		assertThat(download.isRunning()).isTrue();
		assertThat(download.takeArrival()).isFalse();
		waiting.removeFirst().run();

		assertThat(download.isRunning()).isFalse();
		assertThat(download.status()).isEqualTo("Imagen descargada.");
		assertThat(saved()).containsExactly(1);
		assertThat(download.takeArrival()).isTrue();
		assertThat(download.takeArrival()).isFalse();
	}

	@Test
	void onlyOneLinkIsDownloadedAtATime() {
		CapeDownload download = download();

		download.start("a");
		download.start("b");

		assertThat(waiting).hasSize(1);
	}

	@Test
	void aRefusedLinkSaysWhy() {
		CapeDownload download = download();

		download.start("nowhere");
		waiting.removeFirst().run();

		assertThat(download.status()).isEqualTo("No se pudo: no existe.");
		assertThat(download.takeArrival()).isFalse();
		assertThat(download.isRunning()).isFalse();
	}

	@Test
	void aDownloadThatNeverEndsIsGivenUpOn() {
		CapeDownload download = download();
		download.start("a");

		now += CapeDownload.GIVE_UP_MILLIS;

		assertThat(download.isRunning()).isFalse();
		assertThat(download.status()).contains("tardó demasiado");
		download.start("b");
		assertThat(waiting).hasSize(2);
		assertThat(download.isRunning()).isTrue();
	}

	@Test
	void whatArrivesAfterBeingGivenUpOnIsThrownAway() throws IOException {
		sites.put("old", new byte[] {1});
		sites.put("new", new byte[] {2});
		CapeDownload download = download();
		download.start("old");
		now += CapeDownload.GIVE_UP_MILLIS;
		download.start("new");

		waiting.removeLast().run();
		download.takeArrival();
		waiting.removeFirst().run();

		assertThat(saved()).containsExactly(2);
		assertThat(download.takeArrival()).isFalse();
		assertThat(download.status()).isEqualTo("Imagen descargada.");
	}

	@Test
	void aLateImageIsThrownAwayEvenWithNoOtherLinkSince() {
		sites.put("a", new byte[] {1});
		CapeDownload download = download();
		download.start("a");
		now += CapeDownload.GIVE_UP_MILLIS;

		waiting.removeFirst().run();

		assertThat(CapeFolder.linked(dir)).isEmpty();
		assertThat(download.takeArrival()).isFalse();
		assertThat(download.status()).contains("tardó demasiado");
	}

	private CapeDownload download() {
		return new CapeDownload(dir, link -> {
			byte[] data = sites.get(link);
			if (data == null) {
				throw new CapeRejectedException("no existe");
			}
			return new LinkedImage(data, "gif");
		}, waiting::add, () -> now);
	}

	private byte[] saved() throws IOException {
		return Files.readAllBytes(CapeFolder.linked(dir).orElseThrow());
	}
}
