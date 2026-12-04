package me.hazch.pvpclient.performance.texture;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import me.hazch.pvpclient.performance.profiler.ReloadTimes;
import net.minecraft.client.resource.Resource;
import net.minecraft.resource.Identifier;

/**
 * The PNGs of an atlas decoded a few sprites ahead on other cores while the render thread loads the sprites in order. An atlas
 * load opens each sprite's resource and decodes it, one after the other; decoding is the slow half (half a second for a 256x
 * pack) and needs nothing from the game. Resources are still looked up on the render thread, in vanilla's order, exactly
 * when vanilla would have reached them a few sprites later: only {@code ImageIO} runs elsewhere. A lookup that is not the one
 * expected next (another mod changed the loop) turns the prefetch off and leaves everything to vanilla.
 *
 * <p>One instance per atlas load, used from the render thread only.
 */
public final class SpriteDecodes {

	/** {@code ResourceManager.getResource}, as the atlas calls it. */
	@FunctionalInterface
	public interface Lookup {
		Resource get(Identifier id) throws IOException;
	}

	/** {@code TextureUtil.readImage}, as the atlas calls it. */
	@FunctionalInterface
	public interface Decoder {
		BufferedImage read(InputStream stream) throws IOException;
	}

	private static final int SPARE_CORES = 1;
	private static final int MAX_THREADS = 6;
	private static final int AHEAD_PER_THREAD = 2;
	private static final long IDLE_SECONDS = 10;
	private static final int THREADS = Math.max(1, Math.min(MAX_THREADS,
		Runtime.getRuntime().availableProcessors() - SPARE_CORES));
	private static final int AHEAD = THREADS * AHEAD_PER_THREAD;
	private static final ExecutorService POOL = pool();

	private final List<Identifier> order;
	private final Decoder decoder;
	private final ArrayDeque<Pending> ahead = new ArrayDeque<>();
	private int fetched;
	private Pending current;
	private boolean enabled = true;

	/**
	 * @param order   the base resource of every sprite, in the order the atlas load will look them up
	 * @param decoder decodes on the pool, as vanilla's {@code TextureUtil.readImage} would
	 */
	public SpriteDecodes(List<Identifier> order, Decoder decoder) {
		this.order = List.copyOf(order);
		this.decoder = decoder;
	}

	/** The atlas looks up a sprite's resource: the one prefetched for it, its decode already running. */
	public Resource lookup(Identifier id, Lookup lookup) throws IOException {
		current = null;
		if (!enabled) {
			return lookup.get(id);
		}
		fill(lookup);
		Pending next = ahead.peekFirst();
		if (next == null || !next.id.equals(id)) {
			enabled = false;
			return lookup.get(id);
		}
		ahead.removeFirst();
		fill(lookup);
		if (next.failure != null) {
			throw rethrow(next.failure);
		}
		current = next;
		return next.resource;
	}

	/**
	 * The atlas decodes the resource it just looked up: the prefetched image if it is that resource's stream, otherwise
	 * {@code fallback} does it as vanilla would.
	 */
	public BufferedImage decode(InputStream stream, Decoder fallback) throws IOException {
		Pending pending = current;
		current = null;
		if (pending == null || pending.stream != stream) {
			return fallback.read(stream);
		}
		long started = System.nanoTime();
		try {
			return pending.image.join();
		} catch (CompletionException e) {
			throw rethrow(e.getCause());
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.PNG_WAIT, System.nanoTime() - started);
		}
	}

	private void fill(Lookup lookup) {
		while (ahead.size() < AHEAD && fetched < order.size()) {
			Identifier id = order.get(fetched++);
			Pending pending = new Pending(id);
			try {
				pending.resource = lookup.get(id);
				InputStream stream = pending.resource.asStream();
				pending.stream = stream;
				pending.image = CompletableFuture.supplyAsync(() -> read(stream), POOL);
			} catch (IOException | RuntimeException e) {
				pending.failure = e;
			}
			ahead.addLast(pending);
		}
	}

	private BufferedImage read(InputStream stream) {
		try {
			return decoder.read(stream);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Throws what vanilla's call would have thrown: the decode's own exception, unwrapped. */
	private static RuntimeException rethrow(Throwable failure) throws IOException {
		Throwable cause = failure instanceof UncheckedIOException unchecked ? unchecked.getCause() : failure;
		if (cause instanceof IOException io) {
			throw io;
		}
		if (cause instanceof RuntimeException runtime) {
			throw runtime;
		}
		if (cause instanceof Error error) {
			throw error;
		}
		throw new IllegalStateException(cause);
	}

	private static ExecutorService pool() {
		AtomicInteger count = new AtomicInteger();
		ThreadPoolExecutor executor = new ThreadPoolExecutor(THREADS, THREADS, IDLE_SECONDS, TimeUnit.SECONDS,
			new LinkedBlockingQueue<>(), task -> {
				Thread thread = new Thread(task, "PvPClient sprite decode " + count.incrementAndGet());
				thread.setDaemon(true);
				return thread;
			});
		executor.allowCoreThreadTimeOut(true);
		return executor;
	}

	private static final class Pending {
		final Identifier id;
		Resource resource;
		InputStream stream;
		CompletableFuture<BufferedImage> image;
		Throwable failure;

		Pending(Identifier id) {
			this.id = id;
		}
	}
}
