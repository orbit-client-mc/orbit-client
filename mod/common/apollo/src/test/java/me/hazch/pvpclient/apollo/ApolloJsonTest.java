package me.hazch.pvpclient.apollo;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import me.hazch.pvpclient.waypoints.ServerWaypoint;
import org.junit.jupiter.api.Test;

/** The message shapes are those of the examples in the MIT-licensed LunarClient/Apollo documentation. */
class ApolloJsonTest {

	private static final String TYPE = "type.googleapis.com/lunarclient.apollo.";

	private static Optional<ApolloMessage> parse(String json) {
		return ApolloJson.parse(json.replace("TYPE/", TYPE).getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void skipsAModuleWhoseEnableIsNotYesOrNoSoWhatWasSaidBeforeHolds() {
		// Reading it as "off" would lift a restriction the server set earlier.
		for (String enable : new String[] {"\"true\"", "1", "null", "{}"}) {
			assertThat(parse("{\"@type\":\"TYPE/configurable.v1.OverrideConfigurableSettingsMessage\","
				+ "\"configurable_settings\":[{\"apollo_module\":\"combat\",\"enable\":" + enable + "}]}"))
				.as(enable)
				.contains(new ApolloMessage.ModuleSettings(Map.of()));
		}
	}

	@Test
	void readsAWaypointAsTheExamplesWriteIt() {
		Optional<ApolloMessage> message = parse("""
			{"@type":"TYPE/waypoint.v1.DisplayWaypointMessage","name":"KoTH",
			 "location":{"world":"world","x":500,"y":100,"z":-500},
			 "color":{"color":-14336},"prevent_removal":true,"hidden":false}""");

		assertThat(message).contains(new ApolloMessage.DisplayWaypoint(
			new ServerWaypoint("KoTH", "world", 500, 100, -500, 0xFFC800, false, true)));
	}

	@Test
	void acceptsCamelCaseNamesAndFieldsLeftOutAtTheirDefaults() {
		Optional<ApolloMessage> message = parse("""
			{"@type":"TYPE/waypoint.v1.DisplayWaypointMessage","name":"§aPOI",
			 "location":{"world":"world","y":64},"preventRemoval":true}""");

		assertThat(message).contains(new ApolloMessage.DisplayWaypoint(
			new ServerWaypoint("POI", "world", 0, 64, 0, 0xFFFFFF, false, true)));
	}

	@Test
	void readsRemoveShowHideAndReset() {
		assertThat(parse("{\"@type\":\"TYPE/waypoint.v1.RemoveWaypointMessage\",\"name\":\"KoTH\"}"))
			.contains(new ApolloMessage.RemoveWaypoint("KoTH"));
		assertThat(parse("{\"@type\":\"TYPE/waypoint.v1.ShowWaypointMessage\",\"name\":\"KoTH\"}"))
			.contains(new ApolloMessage.SetWaypointHidden("KoTH", false));
		assertThat(parse("{\"@type\":\"TYPE/waypoint.v1.HideWaypointMessage\",\"name\":\"KoTH\"}"))
			.contains(new ApolloMessage.SetWaypointHidden("KoTH", true));
		assertThat(parse("{\"@type\":\"TYPE/waypoint.v1.ResetWaypointsMessage\"}"))
			.contains(new ApolloMessage.ResetWaypoints());
	}

	@Test
	void readsTheWorldName() {
		assertThat(parse("{\"@type\":\"TYPE/player.v1.UpdatePlayerWorldMessage\",\"world\":\"world_nether\"}"))
			.contains(new ApolloMessage.World("world_nether"));
	}

	@Test
	void readsTheModulesTheServerTurnsOnWithTheirYesOrNoOptions() {
		Optional<ApolloMessage> message = parse("""
			{"@type":"TYPE/configurable.v1.OverrideConfigurableSettingsMessage","configurable_settings":[
			 {"apollo_module":"waypoint","enable":true,"properties":{"server-handles-waypoints":false}},
			 {"apolloModule":"combat","enable":true,"properties":{"disable-miss-penalty":true,"text":"x","n":3}},
			 {"apollo_module":"beam"}]}""");

		assertThat(message).contains(new ApolloMessage.ModuleSettings(Map.of(
			"waypoint", new ApolloMessage.Module(true, Map.of("server-handles-waypoints", false)),
			"combat", new ApolloMessage.Module(true, Map.of("disable-miss-penalty", true)),
			"beam", new ApolloMessage.Module(false, Map.of()))));
	}

	/** Dropping the whole message would lose the server's restrictions along with the odd entry. */
	@Test
	void anOddEntryDoesNotLoseTheOtherModules() {
		Optional<ApolloMessage> message = parse("""
			{"@type":"TYPE/configurable.v1.OverrideConfigurableSettingsMessage","configurable_settings":[
			 {},7,{"apollo_module":5},{"apollo_module":"combat","enable":true}]}""");

		assertThat(message).contains(new ApolloMessage.ModuleSettings(
			Map.of("combat", new ApolloMessage.Module(true, Map.of()))));
	}

	@Test
	void ignoresOtherMessagesAndBrokenOnes() {
		String[] ignored = {
			"{\"@type\":\"TYPE/title.v1.DisplayTitleMessage\"}",
			"{\"name\":\"no type\"}",
			"[1,2]",
			"not json",
			"",
			"{\"@type\":\"TYPE/waypoint.v1.DisplayWaypointMessage\",\"name\":\"a\"}",
			"{\"@type\":\"TYPE/waypoint.v1.DisplayWaypointMessage\",\"name\":\"\",\"location\":{\"world\":\"w\"}}",
			"{\"@type\":\"TYPE/waypoint.v1.DisplayWaypointMessage\",\"name\":\"a\",\"location\":{\"world\":\"w\",\"x\":1e300}}",
			"{\"@type\":\"TYPE/waypoint.v1.DisplayWaypointMessage\",\"name\":\"a\",\"location\":{\"world\":\"w\",\"x\":\"1\"}}",
			"{\"@type\":7}",
			"{\"@type\":\"TYPE/player.v1.UpdatePlayerWorldMessage\"}"};
		for (String json : ignored) {
			assertThat(parse(json)).as(json).isEmpty();
		}
	}

	@Test
	void aDeeplyNestedMessageIsRefusedWithoutOverflowingTheStack() {
		String nested = "{\"@type\":\"TYPE/player.v1.UpdatePlayerWorldMessage\",\"world\":\"w\",\"a\":"
			+ "[".repeat(30_000) + "]".repeat(30_000) + "}";

		assertThat(parse(nested)).isEmpty();
	}

	@Test
	void onlyStrictJsonIsRead() {
		String world = "{\"@type\":\"TYPE/player.v1.UpdatePlayerWorldMessage\",\"world\":";

		assertThat(parse(world + "w}")).as("unquoted text").isEmpty();
		assertThat(parse(world + "\"w\"} {}")).as("a second value").isEmpty();
		assertThat(parse(world + "\"w\",\"a\":NaN}")).as("not a JSON number").isEmpty();
	}

	/** A lenient parser reads {@code x"} as one word, so a scan for nesting would take what follows as text. */
	@Test
	void aQuoteInsideAnUnquotedWordCannotHideNesting() {
		String hidden = "{\"@type\":\"TYPE/player.v1.UpdatePlayerWorldMessage\",\"world\":\"w\",\"a\":[x\","
			+ "[".repeat(30_000) + "]".repeat(30_000) + "]}";

		assertThat(parse(hidden)).isEmpty();
	}

	@Test
	void worldNamesLoseFormattingCodesOnBothSides() {
		assertThat(parse("{\"@type\":\"TYPE/player.v1.UpdatePlayerWorldMessage\",\"world\":\"§kworld\"}"))
			.contains(new ApolloMessage.World("world"));
		assertThat(parse("""
			{"@type":"TYPE/waypoint.v1.DisplayWaypointMessage","name":"a","location":{"world":"§kworld"}}"""))
			.contains(new ApolloMessage.DisplayWaypoint(new ServerWaypoint("a", "world", 0, 0, 0, 0xFFFFFF, false, false)));
	}

	@Test
	void bracketsInsideTextDoNotCountAsNesting() {
		String name = "[".repeat(30) + "\\\"{{{";

		assertThat(parse("{\"@type\":\"TYPE/player.v1.UpdatePlayerWorldMessage\",\"world\":\"" + name + "\"}"))
			.isPresent();
	}

	@Test
	void anOversizedMessageIsRefused() {
		String padding = " ".repeat(ApolloJson.MAX_BYTES);

		assertThat(parse("{\"@type\":\"TYPE/waypoint.v1.ResetWaypointsMessage\"}" + padding)).isEmpty();
	}
}
