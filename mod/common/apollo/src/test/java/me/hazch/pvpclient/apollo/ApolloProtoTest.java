package me.hazch.pvpclient.apollo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import me.hazch.pvpclient.waypoints.ServerWaypoint;
import org.junit.jupiter.api.Test;

/**
 * The messages in capitals were serialized by the classes of the Apollo plugin itself and packed in a
 * {@code google.protobuf.Any} as it sends them, so they check the real wire format. The rest are built by hand.
 */
class ApolloProtoTest {

	private static final String TYPE = "type.googleapis.com/lunarclient.apollo.";

	private static final String DISPLAY =
		"0a49747970652e676f6f676c65617069732e636f6d2f6c756e6172636c69656e742e61706f6c6c6f2e776179706f696e" +
		"742e76312e446973706c6179576179706f696e744d65737361676512350a08537061776e20c391120f0a05776f726c64" +
		"10ff0f18800120011a0b08d5fed7faffffffffff0120013001380145000020404a00";
	private static final String DISPLAY_HIDDEN_AT_ORIGIN =
		"0a49747970652e676f6f676c65617069732e636f6d2f6c756e6172636c69656e742e61706f6c6c6f2e776179706f696e" +
		"742e76312e446973706c6179576179706f696e744d65737361676512180a03456e64120f0a0d776f726c645f7468655f" +
		"656e642801";
	private static final String SETTINGS =
		"0a5a747970652e676f6f676c65617069732e636f6d2f6c756e6172636c69656e742e61706f6c6c6f2e636f6e66696775" +
		"7261626c652e76312e4f76657272696465436f6e666967757261626c6553657474696e67734d65737361676512eb010a" +
		"2c1208776179706f696e741801221e0a187365727665722d68616e646c65732d776179706f696e7473120220000a2612" +
		"06636f6d6261741801221a0a1464697361626c652d6d6973732d70656e616c7479120220000a7a120b7365727665725f" +
		"72756c65180122150a0f64697361626c652d736861646572731202200122170a0a6272696768746e6573731209110000" +
		"00000000494022220a14636f6d70657469746976652d636f6d6d616e6473120a32080a061a042f68756222150a066e65" +
		"73746564120b2a090a070a0161120220010a0f120b6d6f645f73657474696e6718010a0612046265616d";
	private static final String WORLD =
		"0a49747970652e676f6f676c65617069732e636f6d2f6c756e6172636c69656e742e61706f6c6c6f2e706c617965722e" +
		"76312e557064617465506c61796572576f726c644d657373616765120e0a0c776f726c645f6e6574686572";
	private static final String REMOVE =
		"0a48747970652e676f6f676c65617069732e636f6d2f6c756e6172636c69656e742e61706f6c6c6f2e776179706f696e" +
		"742e76312e52656d6f7665576179706f696e744d657373616765120a0a08537061776e20c391";
	private static final String HIDE =
		"0a46747970652e676f6f676c65617069732e636f6d2f6c756e6172636c69656e742e61706f6c6c6f2e776179706f696e" +
		"742e76312e48696465576179706f696e744d65737361676512050a03456e64";
	private static final String SHOW =
		"0a46747970652e676f6f676c65617069732e636f6d2f6c756e6172636c69656e742e61706f6c6c6f2e776179706f696e" +
		"742e76312e53686f77576179706f696e744d65737361676512050a03456e64";
	private static final String RESET =
		"0a48747970652e676f6f676c65617069732e636f6d2f6c756e6172636c69656e742e61706f6c6c6f2e776179706f696e" +
		"742e76312e5265736574576179706f696e74734d657373616765";

	private static Optional<ApolloMessage> parse(String hex) {
		return ApolloProto.parse(HexFormat.of().parseHex(hex));
	}

	@Test
	void readsAWaypointWithNegativeCoordinatesAndSkipsWhatItDoesNotUse() {
		assertThat(parse(DISPLAY)).contains(new ApolloMessage.DisplayWaypoint(
			new ServerWaypoint("Spawn Ñ", "world", -1024, 64, -1, 0x55FF55, false, true)));
	}

	@Test
	void readsFieldsLeftOutAtTheirDefaults() {
		assertThat(parse(DISPLAY_HIDDEN_AT_ORIGIN)).contains(new ApolloMessage.DisplayWaypoint(
			new ServerWaypoint("End", "world_the_end", 0, 0, 0, 0xFFFFFF, true, false)));
	}

	@Test
	void readsModuleSettingsKeepingOnlyYesOrNoOptions() {
		assertThat(parse(SETTINGS)).contains(new ApolloMessage.ModuleSettings(Map.of(
			"waypoint", new ApolloMessage.Module(true, Map.of("server-handles-waypoints", false), true),
			"combat", new ApolloMessage.Module(true, Map.of("disable-miss-penalty", false), true),
			"server_rule", new ApolloMessage.Module(true, Map.of("disable-shaders", true), true),
			"mod_setting", new ApolloMessage.Module(true, Map.of(), false),
			"beam", new ApolloMessage.Module(false, Map.of(), false))));
	}

	@Test
	void readsTheOtherMessages() {
		assertThat(parse(WORLD)).contains(new ApolloMessage.World("world_nether"));
		assertThat(parse(REMOVE)).contains(new ApolloMessage.RemoveWaypoint("Spawn Ñ"));
		assertThat(parse(HIDE)).contains(new ApolloMessage.SetWaypointHidden("End", true));
		assertThat(parse(SHOW)).contains(new ApolloMessage.SetWaypointHidden("End", false));
		assertThat(parse(RESET)).contains(new ApolloMessage.ResetWaypoints());
	}

	@Test
	void tellsApartTheMessagesItUsesFromTheRest() {
		assertThat(ApolloProto.isUsed(HexFormat.of().parseHex(DISPLAY))).isTrue();
		assertThat(ApolloProto.isUsed(any("nametag.v1.OverrideNametagMessage", new byte[0]))).isFalse();
		assertThat(ApolloProto.isUsed(new byte[] {10, 100, 1})).isFalse();
		assertThat(ApolloProto.parse(any("nametag.v1.OverrideNametagMessage", new byte[0]))).isEmpty();
	}

	@Test
	void dropsAMessageCutAnywhereOrWhoseLengthsDoNotFit() {
		byte[] whole = HexFormat.of().parseHex(DISPLAY);
		for (int length = 0; length < whole.length; length++) {
			assertThat(ApolloProto.parse(Arrays.copyOf(whole, length))).as("cut at %d", length).isEmpty();
		}
		// A length of about two thousand million, and a varint that never ends.
		assertThat(ApolloProto.parse(new byte[] {10, -1, -1, -1, -1, 7})).isEmpty();
		assertThat(ApolloProto.parse(new byte[] {8, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, 1})).isEmpty();
	}

	@Test
	void dropsGroupsFieldNumberZeroAndAKnownFieldOfTheWrongKind() {
		byte[] name = field(1, "a".getBytes(StandardCharsets.UTF_8));
		assertThat(ApolloProto.parse(any("waypoint.v1.RemoveWaypointMessage", join(name, new byte[] {11})))).isEmpty();
		assertThat(ApolloProto.parse(any("waypoint.v1.RemoveWaypointMessage", join(name, new byte[] {2, 0})))).isEmpty();
		assertThat(ApolloProto.parse(any("waypoint.v1.RemoveWaypointMessage", number(1, 5)))).isEmpty();
	}

	@Test
	void dropsAWaypointWithoutANameOrAPlaceOrOutsideTheWorld() {
		byte[] name = field(1, "a".getBytes(StandardCharsets.UTF_8));
		byte[] world = field(1, "world".getBytes(StandardCharsets.UTF_8));
		String display = "waypoint.v1.DisplayWaypointMessage";

		assertThat(ApolloProto.parse(any(display, field(2, world)))).isEmpty();
		assertThat(ApolloProto.parse(any(display, name))).isEmpty();
		assertThat(ApolloProto.parse(any(display, join(name, field(2, new byte[0]))))).isEmpty();
		// x is zigzag: 4294967294 is 2147483647. One above 32 bits is not a coordinate at all.
		assertThat(ApolloProto.parse(any(display, join(name, field(2, join(world, number(2, 4294967294L))))))).isEmpty();
		assertThat(ApolloProto.parse(any(display, join(name, field(2, join(world, number(2, 4294967296L))))))).isEmpty();
	}

	@Test
	void cleansNamesAsTheJsonFormDoes() {
		byte[] body = field(1, "§aKoTH\n".getBytes(StandardCharsets.UTF_8));

		assertThat(ApolloProto.parse(any("waypoint.v1.RemoveWaypointMessage", body)))
			.contains(new ApolloMessage.RemoveWaypoint("KoTH"));
	}

	@Test
	void skipsOneBadModuleEntryAndKeepsTheRest() {
		byte[] bad = field(1, number(2, 7));
		byte[] good = field(1, join(field(2, "combat".getBytes(StandardCharsets.UTF_8)), number(3, 1)));

		assertThat(ApolloProto.parse(any("configurable.v1.OverrideConfigurableSettingsMessage", join(bad, good))))
			.contains(new ApolloMessage.ModuleSettings(Map.of("combat", new ApolloMessage.Module(true, Map.of(), false))));
	}

	@Test
	void keepsAModuleWhenOneOfItsOptionsIsBroken() {
		// The broken option holds a group, which is not read. Dropping the module would lose the server's "no".
		byte[] module = join(field(2, "combat".getBytes(StandardCharsets.UTF_8)), number(3, 1), field(4, new byte[] {11}));

		assertThat(ApolloProto.parse(any("configurable.v1.OverrideConfigurableSettingsMessage", field(1, module))))
			.contains(new ApolloMessage.ModuleSettings(Map.of("combat", new ApolloMessage.Module(true, Map.of(), true))));
	}

	@Test
	void copiesThousandsOfModuleNamesWithHashesCloseTogetherQuickly() {
		// A server picks these names. Some maps degrade badly when thousands of hashes cluster, and this one is
		// copied on the game thread.
		Map<String, ApolloMessage.Module> modules = new HashMap<>();
		for (char first = 0; first < 128; first++) {
			for (char second = 0; second < 86; second++) {
				modules.put("" + first + second, new ApolloMessage.Module(false, Map.of()));
			}
		}

		assertTimeout(Duration.ofSeconds(1), () -> {
			for (int i = 0; i < 20; i++) {
				new ApolloMessage.ModuleSettings(modules);
			}
		});
	}

	@Test
	void dropsAMessageOverTheSizeLimit() {
		byte[] name = field(1, "a".repeat(ApolloJson.MAX_BYTES).getBytes(StandardCharsets.UTF_8));

		assertThat(ApolloProto.parse(any("waypoint.v1.RemoveWaypointMessage", name))).isEmpty();
	}

	@Test
	void neverThrowsOnDamagedOrRandomBytes() {
		Random random = new Random(1);
		byte[] settings = HexFormat.of().parseHex(SETTINGS);
		for (int i = 0; i < 20_000; i++) {
			byte[] damaged = settings.clone();
			for (int changes = 0; changes <= i % 4; changes++) {
				damaged[random.nextInt(damaged.length)] = (byte) random.nextInt(256);
			}
			ApolloProto.parse(damaged);
			byte[] noise = new byte[random.nextInt(64)];
			random.nextBytes(noise);
			ApolloProto.parse(noise);
		}
	}

	private static byte[] any(String type, byte[] value) {
		return join(field(1, (TYPE + type).getBytes(StandardCharsets.UTF_8)), field(2, value));
	}

	private static byte[] field(int number, byte[] content) {
		return join(varint((long) number << 3 | 2), varint(content.length), content);
	}

	private static byte[] number(int number, long value) {
		return join(varint((long) number << 3), varint(value));
	}

	private static byte[] varint(long value) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		long rest = value;
		while ((rest & ~0x7FL) != 0) {
			out.write((int) (rest & 0x7F) | 0x80);
			rest >>>= 7;
		}
		out.write((int) rest);
		return out.toByteArray();
	}

	private static byte[] join(byte[]... parts) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (byte[] part : parts) {
			out.writeBytes(part);
		}
		return out.toByteArray();
	}
}
