package me.hazch.pvpclient.core.download;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BoundedDownloadTest {

	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	private HttpServer server;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		answer("/file", 200, "hello");
		answer("/broken", 500, "oops");
		server.createContext("/moved", exchange -> {
			exchange.getResponseHeaders().add("Location", "/file");
			exchange.sendResponseHeaders(302, -1);
			exchange.close();
		});
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private void answer(String path, int status, String body) {
		server.createContext(path, exchange -> {
			byte[] data = body.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, data.length);
			exchange.getResponseBody().write(data);
			exchange.close();
		});
	}

	private URI address(String path) {
		return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
	}

	@Test
	void givesTheBytesOfTheFile() throws IOException {
		assertThat(BoundedDownload.fetch(address("/file"), 5, TIMEOUT)).hasValueSatisfying(
			data -> assertThat(data).asString(StandardCharsets.UTF_8).isEqualTo("hello"));
	}

	@Test
	void givesNothingWhenThereIsNoSuchFile() throws IOException {
		assertThat(BoundedDownload.fetch(address("/missing"), 5, TIMEOUT)).isEmpty();
	}

	@Test
	void refusesAFileOverTheLimit() {
		assertThatThrownBy(() -> BoundedDownload.fetch(address("/file"), 4, TIMEOUT))
			.isInstanceOf(IOException.class).hasMessageContaining("limit");
	}

	@Test
	void refusesRedirectsAndErrors() {
		assertThatThrownBy(() -> BoundedDownload.fetch(address("/moved"), 5, TIMEOUT))
			.isInstanceOf(IOException.class).hasMessageContaining("302");
		assertThatThrownBy(() -> BoundedDownload.fetch(address("/broken"), 5, TIMEOUT))
			.isInstanceOf(IOException.class).hasMessageContaining("500");
	}
}
