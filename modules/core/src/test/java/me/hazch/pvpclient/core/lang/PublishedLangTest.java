package me.hazch.pvpclient.core.lang;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpServer;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PublishedLangTest {

	@TempDir
	Path cache;

	private HttpServer server;
	private int status = 200;
	private String body = "{\"feature.pvp.rawInput.name\": \"Raw input\"}";
	private String location;
	private final List<Map<String, String>> handed = new ArrayList<>();

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/lang/", exchange -> {
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			if (location != null) {
				exchange.getResponseHeaders().add("Location", location);
			}
			exchange.sendResponseHeaders(status, status == 200 ? bytes.length : -1);
			if (status == 200) {
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(bytes);
				}
			}
			exchange.close();
		});
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private PublishedLang source() {
		URI folder = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/lang/");
		return PublishedLang.forTest(PublishedLang.Folder.CARDS, cache, LangDownloader.allowingAnyScheme(folder,
			Duration.ofSeconds(5)),
			Runnable::run, LogManager.getLogger("test"));
	}

	@Test
	void aDownloadIsHandedOverAndSavedForTheNextRun() {
		PublishedLang source = source();

		source.refresh("es", handed::add);

		assertThat(handed).containsExactly(Map.of("feature.pvp.rawInput.name", "Raw input"));
		assertThat(source.saved("es")).containsEntry("feature.pvp.rawInput.name", "Raw input");
	}

	@Test
	void aLanguageWithoutAFileForgetsTheSavedOne() throws IOException {
		Files.writeString(cache.resolve("fr.json"), "{\"a.b.name\": \"Vieux\"}");
		status = 404;

		source().refresh("fr", handed::add);

		assertThat(handed).containsExactly(Map.of());
		assertThat(cache.resolve("fr.json")).doesNotExist();
	}

	@Test
	void aFailedOrBrokenDownloadKeepsTheSavedFile() throws IOException {
		Files.writeString(cache.resolve("es.json"), "{\"a.b.name\": \"Guardado\"}");
		PublishedLang source = source();

		status = 500;
		source.refresh("es", handed::add);
		status = 200;
		body = "{\"a.b.name\": 3}";
		source.refresh("es", handed::add);

		assertThat(handed).isEmpty();
		assertThat(source.saved("es")).containsEntry("a.b.name", "Guardado");
	}

	@Test
	void aRedirectIsNotFollowed() {
		status = 302;
		location = "https://example.com/es.json";

		source().refresh("es", handed::add);

		assertThat(handed).isEmpty();
	}

	@Test
	void aBrokenSavedFileIsIgnored() throws IOException {
		Files.writeString(cache.resolve("es.json"), "not json");

		assertThat(source().saved("es")).isEmpty();
	}

	@Test
	void inDevelopmentOnlyTheBuiltInFilesAreUsed() {
		LangSource source = PublishedLang.bundledOnly(LogManager.getLogger("test")).getFirst();

		source.refresh("es", handed::add);

		assertThat(handed).isEmpty();
		assertThat(source.saved("es")).isEmpty();
		assertThat(source.bundled("es")).isNotEmpty();
	}

	@Test
	void theBuiltInFilesCoverSpanishAndEnglish() {
		PublishedLang source = source();

		assertThat(source.bundled("es")).isNotEmpty();
		assertThat(source.bundled("en")).isNotEmpty();
		assertThat(source.bundled("zz")).isEmpty();
	}
}
