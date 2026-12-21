package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WaypointTest {

	/** A server can put the player anywhere, so this is asked before a waypoint is made of that place. */
	@Test
	void knowsWhichPlacesCanHoldAWaypoint() {
		assertThat(Waypoint.fits(0, 64, 0)).isTrue();
		assertThat(Waypoint.fits(Waypoint.MAX_HORIZONTAL, Waypoint.MAX_VERTICAL, -Waypoint.MAX_HORIZONTAL)).isTrue();
		assertThat(Waypoint.fits(0, 5000, 0)).isFalse();
		assertThat(Waypoint.fits(0, -5000, 0)).isFalse();
		assertThat(Waypoint.fits(Waypoint.MAX_HORIZONTAL + 1, 0, 0)).isFalse();
		assertThat(Waypoint.fits(0, 0, Integer.MIN_VALUE)).isFalse();
	}
}
