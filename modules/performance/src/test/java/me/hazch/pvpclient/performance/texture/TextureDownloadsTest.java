package me.hazch.pvpclient.performance.texture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TextureDownloadsTest {

	private static final int FAST_TIMEOUT_MS = 300;

	@TempDir
	Path dir;

	private HttpServer server;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	private URL serve(String path, int status, byte[] body) {
		server.createContext(path, exchange -> {
			exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		});
		return url(path);
	}

	private URL url(String path) {
		try {
			return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path).toURL();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] png(int width, int height) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
		return out.toByteArray();
	}

	@Test
	void downloadsSkinAndWritesCacheFile() throws IOException {
		URL skin = serve("/skin.png", 200, png(64, 64));
		File cache = dir.resolve("ab/abcdef").toFile();

		Optional<BufferedImage> image = TextureDownloads.fetch(skin, cache, Proxy.NO_PROXY);

		assertThat(image).hasValueSatisfying(img -> assertThat(img.getWidth()).isEqualTo(64));
		assertThat(ImageIO.read(cache).getHeight()).isEqualTo(64);
	}

	@Test
	void missingTextureIsEmptyAndNotCached() throws IOException {
		URL missing = serve("/missing.png", 404, new byte[0]);
		File cache = dir.resolve("missing").toFile();

		assertThat(TextureDownloads.fetch(missing, cache, Proxy.NO_PROXY)).isEmpty();
		assertThat(cache).doesNotExist();
	}

	@Test
	void rejectsNonHttpUrls() throws IOException {
		Path local = Files.write(dir.resolve("secret.png"), png(64, 64));

		assertThatIOException().isThrownBy(() -> TextureDownloads.fetch(local.toUri().toURL(), null, Proxy.NO_PROXY));
	}

	@Test
	void rejectsOversizedBodiesAndImages() throws IOException {
		URL huge = serve("/huge.png", 200, new byte[TextureDownloads.MAX_BYTES + 1]);
		URL wide = serve("/wide.png", 200, png(TextureDownloads.MAX_DIMENSION + 1, 1));
		URL notImage = serve("/text.png", 200, "hello".getBytes());
		File cache = dir.resolve("cache").toFile();

		assertThatIOException().isThrownBy(() -> TextureDownloads.fetch(huge, cache, Proxy.NO_PROXY));
		assertThatIOException().isThrownBy(() -> TextureDownloads.fetch(wide, cache, Proxy.NO_PROXY));
		assertThatIOException().isThrownBy(() -> TextureDownloads.fetch(notImage, cache, Proxy.NO_PROXY));
		assertThat(cache).doesNotExist();
	}

	@Test
	void stalledServerTimesOut() {
		CountDownLatch release = new CountDownLatch(1);
		server.createContext("/stall.png", exchange -> {
			try {
				release.await(10, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			exchange.close();
		});
		try {
			long start = System.nanoTime();

			assertThatIOException().isThrownBy(() -> TextureDownloads.fetch(url("/stall.png"), null, Proxy.NO_PROXY, FAST_TIMEOUT_MS));
			assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isLessThan(5_000);
		} finally {
			release.countDown();
		}
	}

	@Test
	void poolThreadsAreNamedDaemons() throws Exception {
		ExecutorService pool = TextureDownloads.newPool("Test Downloader", 2);
		try {
			Thread thread = pool.submit(Thread::currentThread).get(5, TimeUnit.SECONDS);

			assertThat(thread.isDaemon()).isTrue();
			assertThat(thread.getName()).startsWith("Test Downloader #");
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	void neverRunsMoreDownloadsAtOnceThanThreads() throws Exception {
		int threads = 3;
		ExecutorService pool = TextureDownloads.newPool("Test Downloader", threads);
		AtomicInteger running = new AtomicInteger();
		AtomicInteger peak = new AtomicInteger();
		CountDownLatch done = new CountDownLatch(12);
		try {
			for (int i = 0; i < 12; i++) {
				pool.execute(() -> {
					peak.accumulateAndGet(running.incrementAndGet(), Math::max);
					sleepQuietly(20);
					running.decrementAndGet();
					done.countDown();
				});
			}

			assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
			assertThat(peak.get()).isEqualTo(threads);
		} finally {
			pool.shutdownNow();
		}
	}

	private static void sleepQuietly(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
