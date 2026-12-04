package me.hazch.pvpclient.cosmetics.fetch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import me.hazch.pvpclient.cosmetics.list.BadgeListReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BadgeDownloaderTest {

	private HttpServer server;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	@Test
	void downloadsTheListAndItsSignature() throws IOException {
		serve("/v1/list.json", 200, bytes("the list"));
		serve("/v1/list.json.sig", 200, bytes("the signature"));

		SignedList signed = downloader().fetch();

		assertThat(signed.list()).isEqualTo(bytes("the list"));
		assertThat(signed.signature()).isEqualTo(bytes("the signature"));
	}

	@Test
	void cutsOffAListThatIsTooBigEvenWithoutADeclaredLength() {
		server.createContext("/v1/list.json", exchange -> {
			exchange.sendResponseHeaders(200, 0);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(new byte[BadgeListReader.MAX_LIST_BYTES + 1]);
			}
		});

		assertThatThrownBy(() -> downloader().fetch()).isInstanceOf(IOException.class);
	}

	@Test
	void anErrorStatusFails() {
		serve("/v1/list.json", 404, bytes("no"));

		assertThatThrownBy(() -> downloader().fetch()).isInstanceOf(IOException.class).hasMessageContaining("404");
	}

	@Test
	void redirectsAreNotFollowed() {
		server.createContext("/v1/list.json", exchange -> {
			exchange.getResponseHeaders().add("Location", "/elsewhere");
			exchange.sendResponseHeaders(302, -1);
			exchange.close();
		});
		serve("/elsewhere", 200, bytes("moved"));

		assertThatThrownBy(() -> downloader().fetch()).isInstanceOf(IOException.class).hasMessageContaining("302");
	}

	@Test
	void aServerThatNeverAnswersTimesOut() {
		server.createContext("/v1/list.json", exchange -> { });

		assertThatThrownBy(() -> downloader().fetch()).isInstanceOf(IOException.class);
	}

	@Test
	void onlyHttpsAddressesAreAllowed() {
		assertThatThrownBy(() -> new BadgeDownloader(URI.create("http://example.invalid/v1/")))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new BadgeDownloader(URI.create("file:///v1/")))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private BadgeDownloader downloader() {
		URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/");
		return BadgeDownloader.allowingAnyScheme(base, Duration.ofMillis(500));
	}

	private void serve(String path, int status, byte[] body) {
		server.createContext(path, exchange -> respond(exchange, status, body));
	}

	private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
		exchange.sendResponseHeaders(status, body.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(body);
		}
	}

	private static byte[] bytes(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}
}
