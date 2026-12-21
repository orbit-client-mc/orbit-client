package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ServerOriginTest {

	private static final String LISTED = "a.example.net";
	private static final String REMOTE = "b.example.net:25565";

	@Test
	void aDirectJoinKeepsTheListEntryAndItsChoices() {
		ServerOrigin origin = new ServerOrigin(LISTED, "203.0.113.5:25565", false);

		assertThat(origin.address()).isEqualTo(LISTED);
		assertThat(origin.keepsPlayerChoices()).isTrue();
	}

	@Test
	void aTransferIsNamedByWhereItLandedAndKeepsNoChoices() {
		ServerOrigin origin = new ServerOrigin(LISTED, REMOTE, true);

		assertThat(origin.address()).isEqualTo(REMOTE);
		assertThat(origin.keepsPlayerChoices()).isFalse();
	}

	@Test
	void aTransferWithoutAnAddressHasNoWaypointsRatherThanTheEntrys() {
		ServerOrigin origin = new ServerOrigin(LISTED, null, true);

		assertThat(origin.address()).isNull();
		assertThat(WaypointContext.of(false, null, origin.address())).isEmpty();
	}

	@Test
	void aJoinFromTheCommandLineIsNamedByItsConnection() {
		ServerOrigin origin = new ServerOrigin(null, REMOTE, false);

		assertThat(origin.address()).isEqualTo(REMOTE);
		assertThat(origin.keepsPlayerChoices()).isTrue();
	}
}
