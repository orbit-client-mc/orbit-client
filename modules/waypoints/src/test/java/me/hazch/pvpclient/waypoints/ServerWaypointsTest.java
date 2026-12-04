package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ServerWaypointsTest {

	private static ServerWaypoint koth(String world, boolean hidden, boolean preventRemoval) {
		return new ServerWaypoint("KoTH", world, 500, 100, -500, 0xFFC800, hidden, preventRemoval);
	}

	private final ServerWaypoints server = new ServerWaypoints();

	@Test
	void onlyThoseOfTheCurrentWorldThatAreNotHiddenAreDrawn() {
		server.display(koth("world", false, false));

		assertThat(server.visibleHere()).isEmpty();
		server.setWorld("world_nether");
		assertThat(server.visibleHere()).isEmpty();
		server.setWorld("world");
		assertThat(server.visibleHere()).containsExactly(Marker.aboveBlock("KoTH", 500, 100, -500, 0xFFC800));
		server.setHidden("KoTH", true);
		assertThat(server.visibleHere()).isEmpty();
	}

	@Test
	void displayingTheSameNameAgainReplacesIt() {
		server.display(koth("world", false, false));
		server.display(koth("end", false, false));

		assertThat(server.all()).containsExactly(koth("end", false, false));
	}

	@Test
	void thePlayerCannotDeleteOneTheServerProtectsButCanHideIt() {
		server.display(koth("world", false, true));

		assertThat(server.dismiss("KoTH")).isFalse();
		server.setHidden("KoTH", true);

		assertThat(server.all()).containsExactly(koth("world", true, true));
	}

	@Test
	void thePlayerCanDeleteAnUnprotectedOne() {
		server.display(koth("world", false, false));

		assertThat(server.dismiss("KoTH")).isTrue();
		assertThat(server.all()).isEmpty();
	}

	@Test
	void theServerRemovesEvenProtectedOnesAndResetKeepsTheWorld() {
		server.setWorld("world");
		server.display(koth("world", false, true));
		server.remove("KoTH");
		assertThat(server.all()).isEmpty();

		server.display(koth("world", false, true));
		server.reset();
		server.display(koth("world", false, false));

		assertThat(server.visibleHere()).hasSize(1);
	}

	@Test
	void clearingForgetsTheWorldToo() {
		server.setWorld("world");
		server.clear();
		server.display(koth("world", false, false));

		assertThat(server.visibleHere()).isEmpty();
	}

	@Test
	void keepsACappedNumberAndEveryChangeBumpsTheVersion() {
		long before = server.version();
		for (int i = 0; i < ServerWaypoints.MAX; i++) {
			assertThat(server.display(new ServerWaypoint("w" + i, "world", 0, 0, 0, 0, false, false))).isTrue();
		}

		assertThat(server.display(new ServerWaypoint("extra", "world", 0, 0, 0, 0, false, false))).isFalse();
		assertThat(server.display(new ServerWaypoint("w0", "world", 1, 0, 0, 0, false, false))).isTrue();
		assertThat(server.version()).isGreaterThan(before);
	}
}
