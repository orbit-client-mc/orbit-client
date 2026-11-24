package me.hazch.pvpclient.performance.texture;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Skin and cape downloads. Vanilla starts a new thread per texture with no timeouts, so joining a lobby
 * with 100 players spawns 100+ threads at once and a stalled texture host keeps them alive forever. Here
 * they share a small pool, give up after a bounded time and only accept small http(s) images.
 */
public final class TextureDownloads {

	static final int THREADS = 4;
	static final int CONNECT_TIMEOUT_MS = 10_000;
	static final int READ_TIMEOUT_MS = 15_000;
	/** Skins are a few KB; HD capes stay well under this. */
	static final int MAX_BYTES = 1 << 20;
	/** Checked from the header before decoding, so a tiny PNG claiming 30000x30000 never allocates. */
	static final int MAX_DIMENSION = 2048;

	private static final ExecutorService POOL = newPool("PvPClient Texture Downloader", THREADS);

	private TextureDownloads() {
	}

	public static void submit(Runnable download) {
		POOL.execute(download);
	}

	/**
	 * @param cache where vanilla keeps downloaded skins, or {@code null}; only written for a valid image
	 * @return empty when the server answers with a non-2xx status
	 * @throws IOException on network errors, timeouts, non-http(s) URLs and invalid or oversized images
	 */
	public static Optional<BufferedImage> fetch(URL url, File cache, Proxy proxy) throws IOException {
		return fetch(url, cache, proxy, READ_TIMEOUT_MS);
	}

	static Optional<BufferedImage> fetch(URL url, File cache, Proxy proxy, int readTimeoutMs) throws IOException {
		String protocol = url.getProtocol().toLowerCase(Locale.ROOT);
		if (!protocol.equals("http") && !protocol.equals("https")) {
			throw new IOException("Refusing texture URL with protocol " + protocol);
		}
		URLConnection opened = url.openConnection(proxy);
		if (!(opened instanceof HttpURLConnection connection)) {
			throw new IOException("Not an HTTP connection: " + url);
		}
		try {
			connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
			connection.setReadTimeout(readTimeoutMs);
			connection.setDoInput(true);
			connection.setDoOutput(false);
			if (connection.getResponseCode() / 100 != 2) {
				return Optional.empty();
			}
			byte[] body;
			try (InputStream in = connection.getInputStream()) {
				body = in.readNBytes(MAX_BYTES + 1);
			}
			if (body.length > MAX_BYTES) {
				throw new IOException("Texture larger than " + MAX_BYTES + " bytes: " + url);
			}
			BufferedImage image = decode(body);
			if (cache != null) {
				writeCache(cache.toPath(), body);
			}
			return Optional.of(image);
		} finally {
			connection.disconnect();
		}
	}

	private static BufferedImage decode(byte[] body) throws IOException {
		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(body))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				throw new IOException("Not an image");
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
					throw new IOException("Texture size " + width + "x" + height + " not allowed");
				}
				return reader.read(0);
			} finally {
				reader.dispose();
			}
		}
	}

	private static void writeCache(Path cache, byte[] body) throws IOException {
		Path parent = cache.toAbsolutePath().getParent();
		Files.createDirectories(parent);
		Path temp = Files.createTempFile(parent, cache.getFileName().toString(), ".part");
		try {
			Files.write(temp, body);
			Files.move(temp, cache, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	static ExecutorService newPool(String name, int threads) {
		AtomicInteger counter = new AtomicInteger();
		return Executors.newFixedThreadPool(threads, task -> {
			Thread thread = new Thread(task, name + " #" + counter.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		});
	}
}
