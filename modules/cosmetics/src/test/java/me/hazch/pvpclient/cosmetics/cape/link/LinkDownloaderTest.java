package me.hazch.pvpclient.cosmetics.cape.link;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import me.hazch.pvpclient.cosmetics.cape.CapeRejectedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Against a local server, where {@code 127.0.0.1} plays the site with pages and {@code localhost} the media one. */
class LinkDownloaderTest {

	private static final byte[] GIF = {'G', 'I', 'F', '8', '9', 'a', 1, 2, 3};
	private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
	private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 1};

	private HttpServer server;
	private ExecutorService threads;
	private final List<String> asked = new ArrayList<>();
	private final List<String> identities = new ArrayList<>();
	private int port;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getByName(null), 0), 0);
		threads = Executors.newCachedThreadPool();
		server.setExecutor(threads);
		server.start();
		port = server.getAddress().getPort();
	}

	@AfterEach
	void stop() {
		server.stop(0);
		threads.shutdownNow();
	}

	private LinkDownloader downloader() {
		return downloader(Duration.ofSeconds(20));
	}

	private LinkDownloader downloader(Duration deadline) {
		LinkRules rules = LinkRules.forTests(Set.of("127.0.0.1"), Set.of("localhost"));
		return new LinkDownloader(rules, Duration.ofSeconds(5), deadline);
	}

	private String page(String path) {
		return "http://127.0.0.1:" + port + path;
	}

	private String media(String path) {
		return "http://localhost:" + port + path;
	}

	private void serve(String path, int status, String type, byte[] body, String location) {
		server.createContext(path, exchange -> {
			note(exchange);
			if (location != null) {
				exchange.getResponseHeaders().set("Location", location);
			}
			exchange.getResponseHeaders().set("Content-Type", type);
			exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		});
	}

	private synchronized void note(HttpExchange exchange) {
		asked.add(exchange.getRequestURI().getPath());
		identities.add(exchange.getRequestHeaders().getFirst("User-Agent"));
	}

	private void serveImage(String path, byte[] body) {
		serve(path, 200, "image/gif", body, null);
	}

	private void servePage(String path, String html) {
		serve(path, 200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8), null);
	}

	private static String naming(String... images) {
		StringBuilder html = new StringBuilder("<html><head>");
		for (String image : images) {
			html.append("<meta property=\"og:image\" content=\"").append(image).append("\">");
		}
		return html.toString();
	}

	@Test
	void downloadsADirectLinkAndNamesItByWhatItIs() throws Exception {
		serveImage("/a.gif", GIF);
		serveImage("/b", PNG);
		serveImage("/c.gif", JPEG);

		assertThat(downloader().download(media("/a.gif")).data()).isEqualTo(GIF);
		assertThat(downloader().download(media("/a.gif")).extension()).isEqualTo("gif");
		assertThat(downloader().download(media("/b")).extension()).isEqualTo("png");
		// Whatever the address or the server say, the first bytes decide.
		assertThat(downloader().download(media("/c.gif")).extension()).isEqualTo("jpg");
	}

	@Test
	void asksWithoutSayingWhoIsAsking() throws Exception {
		serveImage("/a.gif", GIF);

		downloader().download(media("/a.gif"));

		assertThat(identities).singleElement().asString().doesNotContainIgnoringCase("pvp")
			.doesNotContainIgnoringCase("orbit").doesNotContain("Java");
	}

	/** As Tenor's image server does: anyone who also takes HTML is shown a page around the image. */
	@Test
	void asksAnImageServerForImagesOnly() throws Exception {
		server.createContext("/a.gif", exchange -> {
			boolean takesPages = exchange.getRequestHeaders().getFirst("Accept").contains("text/html");
			byte[] body = takesPages ? "<html lang=\"en\">".getBytes(StandardCharsets.US_ASCII) : GIF;
			exchange.getResponseHeaders().set("Content-Type", takesPages ? "text/html" : "image/gif");
			exchange.sendResponseHeaders(200, body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		});
		servePage("/view", naming(media("/a.gif")));

		assertThat(downloader().download(media("/a.gif")).data()).isEqualTo(GIF);
		assertThat(downloader().download(page("/view")).data()).isEqualTo(GIF);
	}

	@Test
	void takesFromAPageTheGifItNamesRatherThanTheOthers() throws Exception {
		servePage("/view", naming(media("/a.webp"), media("/a.png"), media("/a.gif")));
		serveImage("/a.gif", GIF);

		assertThat(downloader().download(page("/view")).extension()).isEqualTo("gif");
		assertThat(asked).containsExactly("/view", "/a.gif");
	}

	@Test
	void aPageThatNamesAnImageElsewhereIsNotFollowed() throws Exception {
		servePage("/view", naming("https://evil.example/a.gif", page("/own.gif")));

		assertThatThrownBy(() -> downloader().download(page("/view"))).isInstanceOf(CapeRejectedException.class)
			.hasMessageContaining("página");
		assertThat(asked).containsExactly("/view");
	}

	@Test
	void aPageIsOnlyReadFromASiteWithPages() {
		servePage("/view", naming(media("/a.gif")));

		assertThatThrownBy(() -> downloader().download(media("/view"))).isInstanceOf(CapeRejectedException.class);
		assertThat(asked).containsExactly("/view");
	}

	@Test
	void anImageFromAPageCannotBeAnotherPage() {
		servePage("/view", naming(media("/again.gif")));
		servePage("/again.gif", naming(media("/a.gif")));

		assertThatThrownBy(() -> downloader().download(page("/view"))).isInstanceOf(CapeRejectedException.class);
		assertThat(asked).containsExactly("/view", "/again.gif");
	}

	@Test
	void followsARedirectToATrustedSite() throws Exception {
		serve("/old", 302, "text/plain", new byte[0], media("/a.gif"));
		serve("/relative", 301, "text/plain", new byte[0], "/a.gif");
		serveImage("/a.gif", GIF);

		assertThat(downloader().download(media("/old")).data()).isEqualTo(GIF);
		assertThat(downloader().download(media("/relative")).data()).isEqualTo(GIF);
	}

	@Test
	void aRedirectElsewhereIsRefused() {
		serve("/out", 302, "text/plain", new byte[0], "https://evil.example/a.gif");
		serve("/none", 302, "text/plain", new byte[0], null);
		serve("/bad", 302, "text/plain", new byte[0], "ht tp://%%");

		for (String path : new String[] {"/out", "/none", "/bad"}) {
			assertThatThrownBy(() -> downloader().download(media(path))).as(path)
				.isInstanceOf(CapeRejectedException.class);
		}
	}

	@Test
	void aRedirectLoopEnds() {
		serve("/loop", 302, "text/plain", new byte[0], "/loop");

		assertThatThrownBy(() -> downloader().download(media("/loop"))).isInstanceOf(CapeRejectedException.class);
		assertThat(asked).hasSize(LinkDownloader.MAX_REDIRECTS + 1);
	}

	@Test
	void refusesWhatIsNotAnImageWhateverItSaysItIs() {
		serveImage("/script", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
		serveImage("/webp", "RIFF0000WEBP".getBytes(StandardCharsets.US_ASCII));
		serve("/empty", 200, "image/gif", new byte[0], null);

		for (String path : new String[] {"/script", "/webp", "/empty"}) {
			assertThatThrownBy(() -> downloader().download(media(path))).as(path)
				.isInstanceOf(CapeRejectedException.class).hasMessageContaining("PNG, JPG o GIF");
		}
	}

	@Test
	void anErrorAnswerIsReported() {
		serve("/gone", 404, "text/plain", new byte[] {1}, null);

		assertThatThrownBy(() -> downloader().download(media("/gone"))).isInstanceOf(CapeRejectedException.class)
			.hasMessageContaining("404");
	}

	@Test
	void stopsReadingAnImageOverTheLimit() {
		// No length announced: only counting while reading can stop it.
		server.createContext("/endless", exchange -> {
			exchange.sendResponseHeaders(200, 0);
			byte[] block = new byte[1 << 16];
			System.arraycopy(GIF, 0, block, 0, GIF.length);
			try (OutputStream out = exchange.getResponseBody()) {
				while (true) {
					out.write(block);
				}
			}
		});

		assertThatThrownBy(() -> downloader().download(media("/endless"))).isInstanceOf(CapeRejectedException.class)
			.hasMessageContaining("20 MB");
	}

	@Test
	void aTrickleDoesNotKeepTheDownloadGoingForEver() {
		server.createContext("/slow", exchange -> {
			exchange.sendResponseHeaders(200, 0);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(GIF);
				while (true) {
					out.write(1);
					out.flush();
					Thread.sleep(50);
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});

		long started = System.nanoTime();
		assertThatThrownBy(() -> downloader(Duration.ofMillis(600)).download(media("/slow")))
			.isInstanceOf(CapeRejectedException.class).hasMessageContaining("tardó");
		assertThat(System.nanoTime() - started).isLessThan(4_000_000_000L);
	}

	/** Headers that never end: no single wait is long, and none of the answer has arrived to be counted. */
	@Test
	void headersThatNeverEndDoNotKeepTheDownloadGoing() throws Exception {
		try (ServerSocket endless = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			threads.execute(() -> {
				try (Socket socket = endless.accept(); OutputStream out = socket.getOutputStream()) {
					socket.getInputStream().read(new byte[4096]);
					out.write("HTTP/1.1 200 OK\r\n".getBytes(StandardCharsets.US_ASCII));
					for (int i = 0; i < 100; i++) {
						out.write("X-Wait: 1\r\n".getBytes(StandardCharsets.US_ASCII));
						out.flush();
						Thread.sleep(100);
					}
				} catch (IOException e) {
					// The client hung up, as it should.
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			});

			long started = System.nanoTime();
			assertThatThrownBy(() -> downloader(Duration.ofMillis(800))
				.download("http://localhost:" + endless.getLocalPort() + "/a.gif"))
				.isInstanceOf(CapeRejectedException.class).hasMessageContaining("tardó");
			assertThat(System.nanoTime() - started).isLessThan(4_000_000_000L);
		}
	}

	@Test
	void onlyTheStartOfAVeryLongPageIsRead() throws Exception {
		servePage("/long", naming(media("/a.gif")) + " ".repeat(LinkDownloader.PAGE_BYTES * 2));
		serveImage("/a.gif", GIF);

		assertThat(downloader().download(page("/long")).data()).isEqualTo(GIF);
	}

	@Test
	void anUntrustedLinkIsNeverAskedFor() {
		assertThatThrownBy(() -> downloader().download("http://evil.example/a.gif"))
			.isInstanceOf(CapeRejectedException.class);
		assertThat(asked).isEmpty();
	}
}
