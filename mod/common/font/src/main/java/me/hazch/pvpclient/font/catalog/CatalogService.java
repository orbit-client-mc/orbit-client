package me.hazch.pvpclient.font.catalog;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

import me.hazch.pvpclient.core.download.BoundedDownload;
import me.hazch.pvpclient.core.font.FontCatalog;
import me.hazch.pvpclient.font.download.FontStore;
import me.hazch.pvpclient.font.download.RemoteFont;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The font module's {@link FontCatalog}: Fontsource's list of fonts, fetched when the screen is opened and kept on
 * disk for a week, and the installing of a font through the {@link FontStore}.
 *
 * <p>What the catalog says is not trusted (see {@link CatalogReader}) and the fonts it points to have no hash to be
 * compared with: only their shape is checked, and the protection is https to one host, no redirects and size limits.
 */
public final class CatalogService implements FontCatalog {

	/** Where the list comes from. */
	interface Source {
		byte[] get() throws IOException;
	}

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	private static final URI LIST = URI.create("https://api.fontsource.org/v1/fonts");
	private static final Duration MAX_AGE = Duration.ofDays(7);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

	/** Where "now" comes from. */
	interface Clock {
		Instant now();
	}

	private final CatalogCache cache;
	private final FontStore store;
	private final FontSelection selection;
	private final Source source;
	private final Executor executor;
	private final BooleanSupplier isCatalogFace;
	private final Runnable chooseCatalogFace;
	private final Clock clock;

	private volatile List<Entry> entries = List.of();
	private volatile Load load = Load.LOADING;
	private volatile boolean isFetching;
	/** Whether the list in hand is not known to be recent: a screen opening then tries to fetch it. */
	private volatile boolean isStale = true;

	public CatalogService(Path cacheFile, FontStore store, FontSelection selection,
			BooleanSupplier isCatalogFace, Runnable chooseCatalogFace) {
		this(new CatalogCache(cacheFile), store, selection, CatalogService::download,
			task -> Thread.ofVirtual().name("pvpclient-font-list").start(task), isCatalogFace, chooseCatalogFace,
			Instant::now);
	}

	CatalogService(CatalogCache cache, FontStore store, FontSelection selection, Source source, Executor executor,
			BooleanSupplier isCatalogFace, Runnable chooseCatalogFace, Clock clock) {
		this.cache = cache;
		this.store = store;
		this.selection = selection;
		this.source = source;
		this.executor = executor;
		this.isCatalogFace = isCatalogFace;
		this.chooseCatalogFace = chooseCatalogFace;
		this.clock = clock;
	}

	@Override
	public void open() {
		store.scan();
		if (isFetching || load == Load.READY && !isStale) {
			return;
		}
		isFetching = true;
		if (entries.isEmpty()) {
			load = Load.LOADING;
		}
		executor.execute(this::refresh);
	}

	private void refresh() {
		try {
			Optional<CatalogCache.Cached> cached = cache.read();
			cached.ifPresent(found -> publish(found.entries()));
			boolean isFresh = cached.isPresent()
				&& Duration.between(cached.get().savedAt(), clock.now()).compareTo(MAX_AGE) < 0;
			if (isFresh) {
				isStale = false;
				return;
			}
			fetch(cached.isPresent());
		} finally {
			isFetching = false;
		}
	}

	private void fetch(boolean hasOld) {
		try {
			byte[] data = source.get();
			List<Entry> fresh = CatalogReader.parse(data);
			if (fresh.isEmpty()) {
				throw new IOException("The font list has no usable font");
			}
			publish(fresh);
			isStale = false;
			try {
				cache.write(data);
			} catch (IOException e) {
				LOGGER.warn("Could not save the font list", e);
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not get the font list{}", hasOld ? "; using the saved one" : "", e);
			if (!hasOld) {
				load = Load.FAILED;
			}
		}
	}

	private void publish(List<Entry> list) {
		entries = list;
		load = Load.READY;
	}

	@Override
	public Load load() {
		return load;
	}

	@Override
	public List<Entry> entries() {
		return entries;
	}

	@Override
	public Status status(String id) {
		if (!RemoteFont.isValidId(id)) {
			return Status.FAILED;
		}
		RemoteFont font = RemoteFont.unpinned(id);
		if (store.problem(font).isPresent()) {
			return Status.FAILED;
		}
		if (store.isUnderWay(font)) {
			return Status.DOWNLOADING;
		}
		if (!store.isSaved(font)) {
			return Status.AVAILABLE;
		}
		return id.equals(selection.id().orElse(null)) && isCatalogFace.getAsBoolean() ? Status.IN_USE : Status.INSTALLED;
	}

	@Override
	public Problem problem(String id) {
		return RemoteFont.isValidId(id) ? store.problem(RemoteFont.unpinned(id)).orElse(null) : null;
	}

	@Override
	public void use(String id) {
		if (!RemoteFont.isValidId(id)) {
			return;
		}
		try {
			selection.save(id);
		} catch (IOException e) {
			LOGGER.warn("Could not save the chosen font; it holds until the game closes", e);
		}
		chooseCatalogFace.run();
		store.load(RemoteFont.unpinned(id));
	}

	private static byte[] download() throws IOException {
		return BoundedDownload.fetch(LIST, CatalogCache.MAX_BYTES, READ_TIMEOUT)
			.orElseThrow(() -> new IOException("No such list: " + LIST));
	}
}
