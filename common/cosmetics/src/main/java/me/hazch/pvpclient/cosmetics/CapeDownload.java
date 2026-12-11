package me.hazch.pvpclient.cosmetics;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import me.hazch.pvpclient.cosmetics.cape.CapeFolder;
import me.hazch.pvpclient.cosmetics.cape.CapeRejectedException;
import me.hazch.pvpclient.cosmetics.cape.link.LinkDownloader;
import me.hazch.pvpclient.cosmetics.cape.link.LinkedImage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Downloads a pasted link into the cape folder, one at a time and in the background; the editor shows how it goes.
 * Only ever started by the player.
 */
public final class CapeDownload {

	/**
	 * After this long a download is given up on, whatever it is waiting for: another link can be pasted, and what the
	 * old one brings is thrown away. Past the downloader's own deadline, which cannot cut short looking up a name.
	 */
	static final long GIVE_UP_MILLIS = 75_000;
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Cosmetics");

	interface Fetch {
		LinkedImage download(String link) throws CapeRejectedException;
	}

	/** One link being downloaded; told apart from the others by identity. */
	private static final class Run {
		private final long startedMillis;

		private Run(long startedMillis) {
			this.startedMillis = startedMillis;
		}
	}

	private final Path folder;
	private final Fetch fetch;
	private final Executor background;
	private final LongSupplier clockMillis;
	private final AtomicBoolean hasArrived = new AtomicBoolean();
	/** The download whose end is awaited; null when there is none. */
	private volatile Run current;
	/** What to tell the player about the last link, resolved when asked so it follows the game's language. */
	private volatile Supplier<String> status = () -> "";

	public CapeDownload(Path folder) {
		// A thread for each: one that has been given up on may still hold its own.
		this(folder, new LinkDownloader()::download, task -> {
			Thread thread = new Thread(task, "PvPClient cape link");
			thread.setDaemon(true);
			thread.start();
		}, () -> System.nanoTime() / 1_000_000);
	}

	CapeDownload(Path folder, Fetch fetch, Executor background, LongSupplier clockMillis) {
		this.folder = folder;
		this.fetch = fetch;
		this.background = background;
		this.clockMillis = clockMillis;
	}

	/** Does nothing while another link is being downloaded. */
	public synchronized void start(String link) {
		if (isRunning()) {
			return;
		}
		Run run = new Run(clockMillis.getAsLong());
		current = run;
		status = CosmeticsTexts.DOWNLOADING::get;
		background.execute(() -> perform(run, link));
	}

	public boolean isRunning() {
		Run run = current;
		return run != null && !isGivenUp(run);
	}

	/** What to tell the player about the last link; empty before the first. */
	public String status() {
		Run run = current;
		return run != null && isGivenUp(run) ? CosmeticsTexts.DOWNLOAD_TOO_LONG.get() : status.get();
	}

	/** True once for each image that arrived. */
	public boolean takeArrival() {
		return hasArrived.getAndSet(false);
	}

	private boolean isGivenUp(Run run) {
		return clockMillis.getAsLong() - run.startedMillis >= GIVE_UP_MILLIS;
	}

	private void perform(Run run, String link) {
		try {
			save(run, fetch.download(link));
		} catch (CapeRejectedException e) {
			LOGGER.warn("Could not use a cape link: {}", e.getMessage(), e.getCause());
			finish(run, () -> CosmeticsTexts.DOWNLOAD_FAILED.format(e.getMessage()));
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not save the image of a cape link", e);
			finish(run, CosmeticsTexts.DOWNLOAD_NOT_SAVED::get);
		}
	}

	/** Under the lock, so that no other link is started between seeing this one is still awaited and saving it. */
	private synchronized void save(Run run, LinkedImage image) throws IOException {
		if (current != run) {
			return;
		}
		if (isGivenUp(run)) {
			finish(run, CosmeticsTexts.DOWNLOAD_TOO_LONG::get);
			return;
		}
		CapeFolder.saveLinked(folder, image.data(), image.extension());
		hasArrived.set(true);
		finish(run, CosmeticsTexts.DOWNLOADED::get);
	}

	private synchronized void finish(Run run, Supplier<String> message) {
		if (current == run) {
			status = message;
			current = null;
		}
	}
}
