package me.hazch.pvpclient.font.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.download.FileTooBigException;
import me.hazch.pvpclient.core.font.FontCatalog.Load;
import me.hazch.pvpclient.core.font.FontCatalog.Problem;
import me.hazch.pvpclient.core.font.FontCatalog.Status;
import me.hazch.pvpclient.font.download.FontStore;
import me.hazch.pvpclient.font.download.FontStores;
import me.hazch.pvpclient.font.download.SfntFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CatalogServiceTest {

	private static final String LIST = "[{\"id\":\"lora\",\"family\":\"Lora\",\"category\":\"serif\",\"subsets\":[\"latin\"],"
		+ "\"weights\":[400],\"styles\":[\"normal\"]}]";

	@TempDir
	Path folder;

	private final List<Runnable> pending = new ArrayList<>();
	private int fetches;
	private boolean offline;
	private boolean catalogFace;
	private Instant now = Instant.parse("2026-12-11T00:00:00Z");
	private FontSelection selection;
	private FontStore store;
	private byte[] fontFile = SfntFile.bytes();
	private IOException fontFailure;
	private final List<String> requested = new ArrayList<>();

	private CatalogService service() {
		selection = new FontSelection(folder.resolve("selected.json"));
		store = FontStores.of(folder.resolve("cdn"), font -> {
			requested.add(font.id());
			if (fontFailure != null) {
				throw fontFailure;
			}
			return fontFile;
		}, pending::add);
		return new CatalogService(new CatalogCache(folder.resolve("catalog.json")), store, selection, () -> {
			fetches++;
			if (offline) {
				throw new IOException("offline");
			}
			return LIST.getBytes(StandardCharsets.UTF_8);
		}, pending::add, () -> catalogFace, () -> catalogFace = true, () -> now);
	}

	private void run() {
		List<Runnable> tasks = new ArrayList<>(pending);
		pending.clear();
		tasks.forEach(Runnable::run);
	}

	@Test
	void fetchesTheListWhenOpenedAndKeepsItOnDisk() {
		CatalogService service = service();
		service.open();

		assertThat(service.load()).isEqualTo(Load.LOADING);
		run();

		assertThat(service.load()).isEqualTo(Load.READY);
		assertThat(service.entries()).hasSize(1);
		assertThat(folder.resolve("catalog.json")).exists();
	}

	@Test
	void doesNotFetchAgainWhileTheListIsRecentOrAFetchIsUnderWay() {
		CatalogService service = service();
		service.open();
		service.open();
		run();
		service.open();
		run();

		assertThat(fetches).isEqualTo(1);
	}

	@Test
	void usesTheSavedListWithoutFetchingWhileItIsAWeekOldAtMost() throws IOException {
		service().open();
		run();
		fetches = 0;
		now = now.plus(6, ChronoUnit.DAYS);
		// The saved file's time is the real clock's, so the test moves "now" relative to it.
		now = Files.getLastModifiedTime(folder.resolve("catalog.json")).toInstant().plus(6, ChronoUnit.DAYS);

		CatalogService fresh = service();
		fresh.open();
		run();

		assertThat(fresh.load()).isEqualTo(Load.READY);
		assertThat(fetches).isZero();
	}

	@Test
	void fetchesAgainWhenTheSavedListIsOldAndKeepsTheOldOneWhenOffline() throws IOException {
		service().open();
		run();
		fetches = 0;
		offline = true;
		now = Files.getLastModifiedTime(folder.resolve("catalog.json")).toInstant().plus(8, ChronoUnit.DAYS);

		CatalogService stale = service();
		stale.open();
		run();

		assertThat(fetches).isEqualTo(1);
		assertThat(stale.load()).isEqualTo(Load.READY);
		assertThat(stale.entries()).hasSize(1);
	}

	@Test
	void failsWithoutAListAndTriesAgainWhenOpenedAgain() {
		offline = true;
		CatalogService service = service();
		service.open();
		run();

		assertThat(service.load()).isEqualTo(Load.FAILED);

		offline = false;
		service.open();
		run();

		assertThat(service.load()).isEqualTo(Load.READY);
	}

	@Test
	void ignoresASavedListThatIsGarbage() throws IOException {
		Files.writeString(folder.resolve("catalog.json"), "{{{{");
		CatalogService service = service();
		service.open();
		run();

		assertThat(service.load()).isEqualTo(Load.READY);
		assertThat(fetches).isEqualTo(1);
	}

	@Test
	void installsAFontAndMakesItTheCatalogFace() {
		CatalogService service = service();

		assertThat(service.status("lora")).isEqualTo(Status.AVAILABLE);
		service.use("lora");
		assertThat(service.status("lora")).isEqualTo(Status.DOWNLOADING);
		assertThat(catalogFace).isTrue();
		assertThat(selection.id()).hasValue("lora");

		run();
		store.collect();

		assertThat(service.status("lora")).isEqualTo(Status.IN_USE);
		assertThat(requested).containsExactly("lora");
	}

	@Test
	void anInstalledFontThatIsNotTheChosenOneShowsAsInstalled() throws IOException {
		Files.createDirectories(folder.resolve("cdn"));
		Files.write(folder.resolve("cdn").resolve("lora-latest.ttf"), fontFile);
		CatalogService service = service();

		service.open();

		assertThat(service.status("lora")).isEqualTo(Status.INSTALLED);
	}

	@Test
	void reportsWhyADownloadFailed() {
		CatalogService service = service();
		fontFailure = new FileTooBigException(10);
		service.use("lora");
		run();
		store.collect();

		assertThat(service.status("lora")).isEqualTo(Status.FAILED);
		assertThat(service.problem("lora")).isEqualTo(Problem.TOO_BIG);

		fontFailure = new IOException("offline");
		service.use("lora");
		assertThat(service.status("lora")).as("asking again retries").isEqualTo(Status.DOWNLOADING);
		run();
		store.collect();
		assertThat(service.problem("lora")).isEqualTo(Problem.DOWNLOAD);
	}

	@Test
	void reportsAFontWithNoFileOnTheCdn() {
		fontFailure = new java.io.FileNotFoundException("404");
		CatalogService service = service();
		service.use("lora");
		run();
		store.collect();

		assertThat(service.problem("lora")).isEqualTo(Problem.MISSING);
		assertThat(Problem.MISSING.canRetry()).isFalse();
		assertThat(Problem.TOO_BIG.canRetry()).isFalse();
		assertThat(Problem.UNUSABLE.canRetry()).isFalse();
		assertThat(Problem.DOWNLOAD.canRetry()).isTrue();
	}

	@Test
	void aSavedFontThatTheGameCannotDrawStaysFailedUntilTheNextSession() throws IOException {
		Files.createDirectories(folder.resolve("cdn"));
		Files.write(folder.resolve("cdn").resolve("lora-latest.ttf"), fontFile);
		CatalogService service = service();
		service.open();
		store.markUnusable(me.hazch.pvpclient.font.download.RemoteFont.unpinned("lora"));

		service.use("lora");

		assertThat(service.status("lora")).isEqualTo(Status.FAILED);
		assertThat(service.problem("lora")).isEqualTo(Problem.UNUSABLE);
		assertThat(requested).as("nothing to download again").isEmpty();
	}

	@Test
	void reportsAFileThatIsNotAFont() {
		fontFile = "<html>".getBytes(StandardCharsets.UTF_8);
		CatalogService service = service();
		service.use("lora");
		run();
		store.collect();

		assertThat(service.problem("lora")).isEqualTo(Problem.UNUSABLE);
	}

	@Test
	void ignoresIdsThatAreNotSlugs() {
		CatalogService service = service();

		service.use("../../x");

		assertThat(requested).isEmpty();
		assertThat(catalogFace).isFalse();
		assertThat(selection.id()).isEmpty();
	}
}
