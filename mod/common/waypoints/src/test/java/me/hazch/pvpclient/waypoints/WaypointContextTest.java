package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WaypointContextTest {

	@Test
	void aServerIsTheSameWhateverItsCaseDefaultPortOrTrailingDot() {
		for (String address : new String[] {"play.example.net", " Play.Example.NET:25565 ", "play.example.net.",
				"play.example.net.:25565"}) {
			assertThat(WaypointContext.of(false, null, address)).contains("mp:play.example.net");
		}
	}

	@Test
	void anotherPortIsAnotherServer() {
		assertThat(WaypointContext.of(false, null, "localhost:25566")).contains("mp:localhost:25566");
	}

	@Test
	void singleplayerUsesTheSaveFolderEvenIfAnAddressIsGiven() {
		assertThat(WaypointContext.of(true, "New World", "play.example.net")).contains("sp:New World");
	}

	@Test
	void thereIsNoContextWithoutANameToTellWorldsApart() {
		assertThat(WaypointContext.of(true, " ", null)).isEmpty();
		assertThat(WaypointContext.of(false, null, null)).isEmpty();
		assertThat(WaypointContext.of(false, null, ":25565")).isEmpty();
	}

	@Test
	void theLabelDropsThePrefix() {
		assertThat(WaypointContext.label("mp:play.example.net")).isEqualTo("play.example.net");
		assertThat(WaypointContext.label("sp:New World")).isEqualTo("New World");
	}
}
