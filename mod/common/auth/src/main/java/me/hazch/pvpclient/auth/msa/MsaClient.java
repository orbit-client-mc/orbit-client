package me.hazch.pvpclient.auth.msa;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import me.hazch.pvpclient.core.config.StrictJson;

/** One HTTP call per step of the Microsoft, Xbox Live, XSTS and Minecraft services chain. */
public final class MsaClient {

	static final String SCOPE = "XboxLive.signin offline_access";

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);
	/** Headers and body together; the request timeout alone stops waiting once the headers arrive. */
	private static final long RESPONSE_DEADLINE_SECONDS = 30;
	/** Every answer of the chain is a few KB. */
	static final int MAX_RESPONSE_BYTES = 64 * 1024;
	/** The deepest answer (Xbox Live's user claims) nests four levels. */
	private static final int MAX_JSON_DEPTH = 16;
	/** Microsoft gives 15 minutes and a 5 s interval; anything beyond these is not a real device code. */
	private static final int MAX_CODE_LIFETIME_SECONDS = 3600;
	private static final int MAX_POLL_INTERVAL_SECONDS = 60;
	private static final Pattern DEVICE_CODE = Pattern.compile("[\\x21-\\x7E]{1,2048}");
	/** Shown on screen and sent URL-encoded; Microsoft's are 8 letters and digits. */
	private static final Pattern USER_CODE = Pattern.compile("[\\x21-\\x7E]{1,64}");
	/** The device-code standard (RFC 8628) makes the interval optional, 5 s when absent. */
	private static final int DEFAULT_POLL_INTERVAL_SECONDS = 5;
	/** Goes into {@code XBL3.0 x=<uhs>;<token>}, so no separators. */
	private static final Pattern USER_HASH = Pattern.compile("[A-Za-z0-9_-]{1,128}");
	private static final Pattern OAUTH_ERROR = Pattern.compile("[a-z_]{1,64}");
	/** The game's own rule for a player name (StringUtil.isValidPlayerName): up to 16 printable ASCII. */
	private static final Pattern PROFILE_NAME = Pattern.compile("[\\x21-\\x7E]{1,16}");
	private static final Pattern PROFILE_ID = Pattern.compile("[0-9a-fA-F]{32}");
	private static final int HTTP_OK = 200;
	private static final int HTTP_UNAUTHORIZED = 401;
	private static final int HTTP_NOT_FOUND = 404;
	private static final long XERR_NO_XBOX_ACCOUNT = 2148916233L;
	private static final long XERR_COUNTRY_BLOCKED = 2148916235L;
	private static final long XERR_ADULT_VERIFICATION = 2148916236L;
	private static final long XERR_CHILD_ACCOUNT = 2148916238L;

	/** Result of one poll of the device-code token endpoint. */
	public sealed interface Poll permits Poll.Pending, Poll.SlowDown, Poll.Done {
		record Pending() implements Poll {
		}

		record SlowDown() implements Poll {
		}

		record Done(MicrosoftTokens tokens) implements Poll {
		}
	}

	public record MicrosoftTokens(String accessToken, String refreshToken) {
		@Override
		public String toString() {
			return "MicrosoftTokens[<redacted>]";
		}
	}

	record XboxToken(String token, String userHash) {
		@Override
		public String toString() {
			return "XboxToken[<redacted>]";
		}
	}

	private final String clientId;
	private final MsaEndpoints endpoints;
	private final HttpClient http;

	public MsaClient(String clientId, MsaEndpoints endpoints) {
		if (clientId == null || clientId.isBlank()) {
			throw new IllegalArgumentException("Microsoft client ID is missing");
		}
		this.clientId = clientId;
		this.endpoints = Objects.requireNonNull(endpoints, "endpoints");
		this.http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();
	}

	public DeviceCode startDeviceCode() throws AuthException {
		JsonObject json = requireOk(postForm(endpoints.deviceCode(), Map.of("client_id", clientId, "scope", SCOPE)),
			"Microsoft did not start the login");
		return new DeviceCode(ResponseFields.text(json, "device_code", DEVICE_CODE),
			ResponseFields.text(json, "user_code", USER_CODE),
			ResponseFields.verificationUri(json, "verification_uri"),
			ResponseFields.seconds(json, "expires_in", 1, MAX_CODE_LIFETIME_SECONDS),
			json.has("interval")
				? ResponseFields.seconds(json, "interval", 1, MAX_POLL_INTERVAL_SECONDS)
				: DEFAULT_POLL_INTERVAL_SECONDS);
	}

	public Poll pollDeviceCode(DeviceCode code) throws AuthException {
		Response response = postForm(endpoints.token(), Map.of(
			"grant_type", "urn:ietf:params:oauth:grant-type:device_code",
			"client_id", clientId,
			"device_code", code.deviceCode()));
		if (response.status() == HTTP_OK) {
			return new Poll.Done(tokens(response.json()));
		}
		String error = ResponseFields.optionalText(response.json(), "error", OAUTH_ERROR, "");
		return switch (error) {
			case "authorization_pending" -> new Poll.Pending();
			case "slow_down" -> new Poll.SlowDown();
			case "authorization_declined" -> throw new AuthException("Login cancelled in the browser");
			case "expired_token" -> throw new AuthException("The login code expired; start the game again");
			default -> throw new AuthException("Microsoft rejected the login (" + error + ")");
		};
	}

	/** @return empty when the refresh token is no longer valid (the player must log in again) */
	public Optional<MicrosoftTokens> refresh(String refreshToken) throws AuthException {
		Response response = postForm(endpoints.token(), Map.of(
			"grant_type", "refresh_token",
			"client_id", clientId,
			"refresh_token", refreshToken,
			"scope", SCOPE));
		return response.status() == HTTP_OK ? Optional.of(tokens(response.json())) : Optional.empty();
	}

	XboxToken xboxLive(String microsoftAccessToken) throws AuthException {
		JsonObject properties = new JsonObject();
		properties.addProperty("AuthMethod", "RPS");
		properties.addProperty("SiteName", "user.auth.xboxlive.com");
		properties.addProperty("RpsTicket", "d=" + microsoftAccessToken);
		JsonObject body = new JsonObject();
		body.add("Properties", properties);
		body.addProperty("RelyingParty", "http://auth.xboxlive.com");
		body.addProperty("TokenType", "JWT");
		return xboxToken(requireOk(postJson(endpoints.xboxLive(), body), "Xbox Live rejected the login"));
	}

	XboxToken xsts(XboxToken xboxLive) throws AuthException {
		JsonArray userTokens = new JsonArray();
		userTokens.add(xboxLive.token());
		JsonObject properties = new JsonObject();
		properties.addProperty("SandboxId", "RETAIL");
		properties.add("UserTokens", userTokens);
		JsonObject body = new JsonObject();
		body.add("Properties", properties);
		body.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
		body.addProperty("TokenType", "JWT");
		Response response = postJson(endpoints.xsts(), body);
		if (response.status() == HTTP_UNAUTHORIZED) {
			throw new AuthException(xstsError(response.json()));
		}
		return xboxToken(requireOk(response, "Xbox Live (XSTS) rejected the login"));
	}

	String minecraftToken(XboxToken xsts) throws AuthException {
		JsonObject body = new JsonObject();
		body.addProperty("identityToken", "XBL3.0 x=" + xsts.userHash() + ";" + xsts.token());
		JsonObject json = requireOk(postJson(endpoints.minecraftLogin(), body),
			"Minecraft services rejected the Xbox login (is the client ID approved for Minecraft?)");
		return ResponseFields.token(json, "access_token");
	}

	MinecraftSession profile(String minecraftToken) throws AuthException {
		Response response = send(HttpRequest.newBuilder(endpoints.profile())
			.header("Authorization", "Bearer " + minecraftToken)
			.GET());
		if (response.status() == HTTP_NOT_FOUND) {
			throw new AuthException("This Microsoft account does not own Minecraft: Java Edition");
		}
		JsonObject json = requireOk(response, "Could not read the Minecraft profile");
		return new MinecraftSession(ResponseFields.text(json, "name", PROFILE_NAME),
			ResponseFields.text(json, "id", PROFILE_ID), minecraftToken);
	}

	private static String xstsError(JsonObject json) {
		long code = ResponseFields.optionalLong(json, "XErr", 0);
		if (code == XERR_NO_XBOX_ACCOUNT) {
			return "This Microsoft account has no Xbox profile; create one at xbox.com and try again";
		}
		if (code == XERR_COUNTRY_BLOCKED) {
			return "Xbox Live is not available in this account's country";
		}
		if (code == XERR_ADULT_VERIFICATION) {
			return "This account needs adult verification on xbox.com";
		}
		if (code == XERR_CHILD_ACCOUNT) {
			return "Child accounts must be added to a Microsoft family to play";
		}
		return "Xbox Live (XSTS) rejected the login (XErr " + code + ")";
	}

	private static MicrosoftTokens tokens(JsonObject json) throws AuthException {
		return new MicrosoftTokens(ResponseFields.token(json, "access_token"), ResponseFields.token(json, "refresh_token"));
	}

	private static XboxToken xboxToken(JsonObject json) throws AuthException {
		JsonElement claims = json.get("DisplayClaims");
		JsonElement users = claims != null && claims.isJsonObject() ? claims.getAsJsonObject().get("xui") : null;
		if (users == null || !users.isJsonArray() || users.getAsJsonArray().isEmpty()
				|| !users.getAsJsonArray().get(0).isJsonObject()) {
			throw new AuthException("Unexpected Xbox Live response");
		}
		String userHash = ResponseFields.text(users.getAsJsonArray().get(0).getAsJsonObject(), "uhs", USER_HASH);
		return new XboxToken(ResponseFields.token(json, "Token"), userHash);
	}

	private static JsonObject requireOk(Response response, String message) throws AuthException {
		if (response.status() != HTTP_OK) {
			throw new AuthException(message + " (HTTP " + response.status() + ")");
		}
		return response.json();
	}

	/** Its JSON can hold tokens, so it is never printed. */
	record Response(int status, JsonObject json) {
		@Override
		public String toString() {
			return "Response[status=" + status + ", <redacted>]";
		}
	}

	private Response postForm(URI uri, Map<String, String> fields) throws AuthException {
		String form = new LinkedHashMap<>(fields).entrySet().stream()
			.map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
			.collect(Collectors.joining("&"));
		return send(HttpRequest.newBuilder(uri)
			.header("Content-Type", "application/x-www-form-urlencoded")
			.POST(HttpRequest.BodyPublishers.ofString(form)));
	}

	private Response postJson(URI uri, JsonObject body) throws AuthException {
		return send(HttpRequest.newBuilder(uri)
			.header("Content-Type", "application/json")
			.header("Accept", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(body.toString())));
	}

	private Response send(HttpRequest.Builder request) throws AuthException {
		CompletableFuture<HttpResponse<byte[]>> pending = http.sendAsync(request.timeout(REQUEST_TIMEOUT).build(),
			info -> new BoundedBody(MAX_RESPONSE_BYTES));
		try {
			HttpResponse<byte[]> response = pending.get(RESPONSE_DEADLINE_SECONDS, TimeUnit.SECONDS);
			String body = new String(response.body(), StandardCharsets.UTF_8);
			JsonElement parsed = body.isBlank() ? new JsonObject() : StrictJson.parse(body, MAX_JSON_DEPTH);
			return new Response(response.statusCode(), parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject());
		} catch (JsonParseException e) {
			throw new AuthException("Unexpected login response: not JSON", e);
		} catch (ExecutionException e) {
			Throwable cause = e.getCause() == null ? e : e.getCause();
			throw new AuthException("Network error during login: " + cause.getMessage(), cause);
		} catch (TimeoutException e) {
			pending.cancel(true);
			throw new AuthException("The login server did not answer in time", e);
		} catch (InterruptedException e) {
			pending.cancel(true);
			Thread.currentThread().interrupt();
			throw new AuthException("Login interrupted", e);
		}
	}
}
