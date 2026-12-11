package me.hazch.pvpclient.security.pack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerPackDownloaderTest {

	private static final byte[] PACK = "fake zip bytes".getBytes(StandardCharsets.UTF_8);
	private static final ServerPackDownloader.Progress NO_PROGRESS = new ServerPackDownloader.Progress() {
	};

	@TempDir
	Path dir;

	private HttpServer server;
	private final List<Map<String, List<String>>> requestHeaders = new CopyOnWriteArrayList<>();
	private ServerPackDownloader downloader;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/pack.zip", exchange -> {
			requestHeaders.add(Map.copyOf(exchange.getRequestHeaders()));
			exchange.sendResponseHeaders(200, PACK.length);
			try (OutputStream body = exchange.getResponseBody()) {
				body.write(PACK);
			}
		});
		server.createContext("/missing.zip", exchange -> {
			exchange.sendResponseHeaders(404, -1);
			exchange.close();
		});
		server.createContext("/slow.zip", exchange -> {
			try {
				Thread.sleep(2_000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			exchange.close();
		});
		server.setExecutor(Executors.newCachedThreadPool());
		server.start();
		downloader = new ServerPackDownloader(Executors.newSingleThreadExecutor(), Duration.ofSeconds(2), Duration.ofMillis(300));
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	private URI uri(String path) {
		return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
	}

	private static String sha1(byte[] data) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
	}

	private void download(String path, Optional<String> hash, long maxBytes, Path target) {
		downloader.download(uri(path), target, hash, maxBytes, NO_PROGRESS, Proxy.NO_PROXY, () -> false)
			.orTimeout(5, TimeUnit.SECONDS)
			.join();
	}

	@Test
	void downloadsAndVerifiesHash() throws Exception {
		Path target = dir.resolve("pack");

		download("/pack.zip", Optional.of(sha1(PACK)), 1_000, target);

		assertThat(target).hasBinaryContent(PACK);
	}

	@Test
	void hashMismatchFailsAndLeavesNoFile() {
		Path target = dir.resolve("pack");

		assertThatThrownBy(() -> download("/pack.zip", Optional.of("0".repeat(40)), 1_000, target))
			.isInstanceOf(CompletionException.class)
			.hasMessageContaining("hash");
		assertThat(target).doesNotExist();
		assertThat(dir).isEmptyDirectory();
	}

	@Test
	void oversizedPackIsRejected() {
		Path target = dir.resolve("pack");

		assertThatThrownBy(() -> download("/pack.zip", Optional.empty(), 4, target))
			.isInstanceOf(CompletionException.class)
			.hasMessageContaining("limit");
		assertThat(dir).isEmptyDirectory();
	}

	@Test
	void httpErrorFails() {
		assertThatThrownBy(() -> download("/missing.zip", Optional.empty(), 1_000, dir.resolve("pack")))
			.isInstanceOf(CompletionException.class)
			.hasMessageContaining("404");
	}

	@Test
	void stalledServerTimesOut() {
		assertThatThrownBy(() -> download("/slow.zip", Optional.empty(), 1_000, dir.resolve("pack")))
			.isInstanceOf(CompletionException.class)
			.hasMessageContaining("timed out");
	}

	@Test
	void doesNotSendPlayerIdentityHeaders() throws Exception {
		download("/pack.zip", Optional.empty(), 1_000, dir.resolve("pack"));

		assertThat(requestHeaders).singleElement()
			.satisfies(headers -> assertThat(headers.keySet()).noneMatch(name -> name.toLowerCase().startsWith("x-minecraft")));
	}

	@Test
	void parsesOnlyFullSha1Hashes() {
		assertThat(ServerPackDownloader.expectedSha1("A".repeat(40))).contains("a".repeat(40));
		assertThat(ServerPackDownloader.expectedSha1("")).isEmpty();
		assertThat(ServerPackDownloader.expectedSha1("legacy")).isEmpty();
		assertThat(ServerPackDownloader.expectedSha1(null)).isEmpty();
	}

	@Test
	void unsupportedSchemeIsRejected() throws Exception {
		Path secret = Files.writeString(dir.resolve("secret.txt"), "x");

		assertThatThrownBy(() -> downloader.download(secret.toUri(), dir.resolve("pack"), Optional.empty(), 1_000, NO_PROGRESS, Proxy.NO_PROXY, () -> false).join())
			.isInstanceOf(CompletionException.class)
			.hasMessageContaining("scheme");
	}
}
