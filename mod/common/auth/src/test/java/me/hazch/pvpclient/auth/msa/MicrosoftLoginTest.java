package me.hazch.pvpclient.auth.msa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import me.hazch.pvpclient.auth.store.RefreshTokenStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MicrosoftLoginTest {

	private static final String UUID = "069a79f444e94726a5befca90e38aaf5";

	@TempDir
	Path dir;

	private HttpServer server;
	private final Map<String, String> lastBodies = new ConcurrentHashMap<>();
	private final AtomicInteger tokenPolls = new AtomicInteger();
	private final List<DeviceCode> prompts = new ArrayList<>();
	private final List<Long> sleeps = new ArrayList<>();

	private int xstsStatus = 200;
	private String xstsBody = "{\"Token\":\"xsts-token\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"uhs123\"}]}}";
	private int profileStatus = 200;
	private int pendingPolls = 1;
	private String deviceCodeBody = """
		{"device_code":"dev-code","user_code":"ABCD-EFGH","verification_uri":"https://microsoft.com/link",
		 "expires_in":900,"interval":1}""";
	private String profileBody = "{\"id\":\"" + UUID + "\",\"name\":\"hazch\"}";

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		route("/devicecode", ex -> respond(ex, 200, deviceCodeBody));
		route("/token", ex -> {
			String body = lastBodies.get("/token");
			if (body.contains("grant_type=refresh_token")) {
				respond(ex, body.contains("refresh_token=stored-refresh") ? 200 : 400, body.contains("stored-refresh")
					? "{\"access_token\":\"ms-access\",\"refresh_token\":\"rotated-refresh\"}"
					: "{\"error\":\"invalid_grant\"}");
				return;
			}
			if (tokenPolls.incrementAndGet() <= pendingPolls) {
				respond(ex, 400, "{\"error\":\"authorization_pending\"}");
			} else {
				respond(ex, 200, "{\"access_token\":\"ms-access\",\"refresh_token\":\"new-refresh\"}");
			}
		});
		route("/xbl", ex -> respond(ex, 200, "{\"Token\":\"xbl-token\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"uhs123\"}]}}"));
		route("/xsts", ex -> respond(ex, xstsStatus, xstsBody));
		route("/login", ex -> respond(ex, 200, "{\"access_token\":\"mc-access\",\"expires_in\":86400}"));
		route("/profile", ex -> respond(ex, profileStatus, profileStatus == 200
			? profileBody
			: "{\"error\":\"NOT_FOUND\"}"));
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private interface Handler {
		void handle(HttpExchange exchange) throws IOException;
	}

	private void route(String path, Handler handler) {
		server.createContext(path, exchange -> {
			lastBodies.put(path, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			lastBodies.put(path + ":auth", String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
			handler.handle(exchange);
		});
	}

	private static void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private MsaEndpoints endpoints() {
		String base = "http://127.0.0.1:" + server.getAddress().getPort();
		return new MsaEndpoints(URI.create(base + "/devicecode"), URI.create(base + "/token"), URI.create(base + "/xbl"),
			URI.create(base + "/xsts"), URI.create(base + "/login"), URI.create(base + "/profile"));
	}

	private RefreshTokenStore store() {
		return new RefreshTokenStore(dir.resolve("account.json"));
	}

	private MicrosoftLogin login(RefreshTokenStore store) {
		return new MicrosoftLogin(new MsaClient("test-client", endpoints()), store, prompts::add, sleeps::add);
	}

	@Test
	void deviceCodeFlowReturnsSessionAndStoresRefreshToken() throws Exception {
		RefreshTokenStore store = store();

		MinecraftSession session = login(store).login();

		assertThat(session.username()).isEqualTo("hazch");
		assertThat(session.uuid()).isEqualTo(UUID);
		assertThat(session.accessToken()).isEqualTo("mc-access");
		assertThat(prompts).singleElement().satisfies(code -> {
			assertThat(code.userCode()).isEqualTo("ABCD-EFGH");
			assertThat(code.linkUri().toString()).isEqualTo("https://www.microsoft.com/link?otc=ABCD-EFGH");
		});
		assertThat(tokenPolls).hasValue(2);
		assertThat(store.read()).contains("new-refresh");
		assertThat(lastBodies.get("/devicecode")).contains("client_id=test-client").contains("XboxLive.signin");
		assertThat(lastBodies.get("/login")).contains("XBL3.0 x=uhs123;xsts-token");
		assertThat(lastBodies.get("/profile:auth")).isEqualTo("Bearer mc-access");
	}

	@Test
	void storedRefreshTokenSkipsTheDeviceCodeAndIsRotated() throws Exception {
		RefreshTokenStore store = store();
		store.write("stored-refresh");

		MinecraftSession session = login(store).login();

		assertThat(session.username()).isEqualTo("hazch");
		assertThat(prompts).isEmpty();
		assertThat(store.read()).contains("rotated-refresh");
	}

	@Test
	void expiredRefreshTokenFallsBackToDeviceCode() throws Exception {
		RefreshTokenStore store = store();
		store.write("revoked-refresh");

		login(store).login();

		assertThat(prompts).hasSize(1);
		assertThat(store.read()).contains("new-refresh");
	}

	@Test
	void resumeIsSilentAndEmptyWithoutAStoredLogin() throws Exception {
		assertThat(login(store()).resume()).isEmpty();
		assertThat(prompts).isEmpty();
		assertThat(tokenPolls).hasValue(0);
	}

	@Test
	void resumeUsesTheStoredLoginWithoutABrowser() throws Exception {
		RefreshTokenStore store = store();
		store.write("stored-refresh");

		assertThat(login(store).resume()).hasValueSatisfying(session -> assertThat(session.username()).isEqualTo("hazch"));
		assertThat(prompts).isEmpty();
	}

	@Test
	void forgetRemovesTheStoredLogin() throws Exception {
		RefreshTokenStore store = store();
		store.write("stored-refresh");

		login(store).forget();

		assertThat(store.read()).isEmpty();
	}

	@Test
	void accountWithoutXboxProfileGetsAClearError() {
		xstsStatus = 401;
		xstsBody = "{\"XErr\":2148916233}";

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("Xbox");
	}

	@Test
	void accountWithoutMinecraftGetsAClearError() {
		profileStatus = 404;

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("Minecraft");
	}

	@Test
	void oversizedResponseIsRefusedWithoutBufferingIt() {
		profileBody = "{\"id\":\"" + UUID + "\",\"name\":\"hazch\",\"pad\":\""
			+ "x".repeat(MsaClient.MAX_RESPONSE_BYTES) + "\"}";

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("larger than");
	}

	@Test
	void deviceCodeWithoutItsTimingsIsALoginErrorNotACrash() {
		deviceCodeBody = "{\"device_code\":\"dev\",\"user_code\":\"ABCD-EFGH\","
			+ "\"verification_uri\":\"https://microsoft.com/link\",\"expires_in\":\"soon\"}";

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("expires_in");
	}

	@Test
	void deviceCodeWithoutAnIntervalIsPolledEveryFiveSeconds() throws Exception {
		deviceCodeBody = "{\"device_code\":\"dev\",\"user_code\":\"ABCD-EFGH\","
			+ "\"verification_uri\":\"https://www.microsoft.com/link\",\"expires_in\":900}";

		login(store()).login();

		assertThat(sleeps).containsExactly(5000L);
	}

	@Test
	void verificationPageOutsideMicrosoftIsRefused() {
		deviceCodeBody = "{\"device_code\":\"dev\",\"user_code\":\"ABCD-EFGH\","
			+ "\"verification_uri\":\"http://microsoft.com.example/link\",\"expires_in\":900,\"interval\":5}";

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("verification_uri");
	}

	@Test
	void profileWithAnInvalidIdIsRefused() {
		profileBody = "{\"id\":\"not-a-uuid\",\"name\":\"hazch\"}";

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("id");
	}

	@Test
	void xstsErrorThatIsNotANumberStillGivesALoginError() {
		xstsStatus = 401;
		xstsBody = "{\"XErr\":{\"nested\":true}}";

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("XErr 0");
	}

	@Test
	void responseThatIsNotJsonIsALoginError() {
		profileBody = "<html>maintenance</html>";

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("not JSON");
	}

	@Test
	void sessionNeverPrintsItsToken() throws Exception {
		MinecraftSession session = login(store()).login();

		assertThat(session.toString()).doesNotContain("mc-access").contains("hazch");
	}

	@Test
	void deeplyNestedResponseIsALoginErrorNotAStackOverflow() {
		int depth = MsaClient.MAX_RESPONSE_BYTES / 2 - 1;
		profileBody = "[".repeat(depth) + "]".repeat(depth);

		assertThatThrownBy(() -> login(store()).login())
			.isInstanceOf(AuthException.class)
			.hasMessageContaining("not JSON");
	}

	@Test
	void responseNeverPrintsItsTokens() {
		JsonObject json = new JsonObject();
		json.addProperty("access_token", "ms-access");

		assertThat(new MsaClient.Response(200, json).toString()).doesNotContain("ms-access").contains("200");
	}
}
