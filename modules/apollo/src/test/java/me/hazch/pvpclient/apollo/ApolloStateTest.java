package me.hazch.pvpclient.apollo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import me.hazch.pvpclient.waypoints.ServerWaypoint;
import me.hazch.pvpclient.waypoints.ServerWaypoints;
import org.junit.jupiter.api.Test;

class ApolloStateTest {

	private static final ServerWaypoint KOTH = new ServerWaypoint("KoTH", "world", 1, 2, 3, 0, false, false);

	private final ServerWaypoints waypoints = new ServerWaypoints();
	private final ApolloState state = new ApolloState(waypoints);

	private static ApolloMessage settings(String module, boolean enabled, Map<String, Boolean> flags) {
		return new ApolloMessage.ModuleSettings(Map.of(module, new ApolloMessage.Module(enabled, flags)));
	}

	@Test
	void waypointsAreOnlyTakenWhileTheServerHasTheModuleOn() {
		assertThat(state.apply(new ApolloMessage.DisplayWaypoint(KOTH))).isFalse();
		assertThat(waypoints.all()).isEmpty();

		state.apply(settings("waypoint", true, Map.of()));

		assertThat(state.apply(new ApolloMessage.DisplayWaypoint(KOTH))).isTrue();
		assertThat(waypoints.all()).containsExactly(KOTH);
	}

	@Test
	void turningTheModuleOffRemovesItsWaypoints() {
		state.apply(settings("waypoint", true, Map.of()));
		state.apply(new ApolloMessage.DisplayWaypoint(KOTH));

		state.apply(settings("waypoint", false, Map.of()));

		assertThat(waypoints.all()).isEmpty();
	}

	@Test
	void aMessageAboutOneModuleLeavesTheOthersAsTheyWere() {
		state.apply(settings("waypoint", true, Map.of()));
		state.apply(settings("combat", true, Map.of()));

		assertThat(state.apply(new ApolloMessage.DisplayWaypoint(KOTH))).isTrue();
	}

	@Test
	void showsHidesRemovesResetsAndTracksTheWorld() {
		state.apply(settings("waypoint", true, Map.of()));
		state.apply(new ApolloMessage.World("world"));
		state.apply(new ApolloMessage.DisplayWaypoint(KOTH));
		state.apply(new ApolloMessage.SetWaypointHidden("KoTH", true));
		assertThat(waypoints.visibleHere()).isEmpty();
		state.apply(new ApolloMessage.SetWaypointHidden("KoTH", false));
		assertThat(waypoints.visibleHere()).hasSize(1);
		state.apply(new ApolloMessage.RemoveWaypoint("KoTH"));
		assertThat(waypoints.all()).isEmpty();
		state.apply(new ApolloMessage.DisplayWaypoint(KOTH));
		state.apply(new ApolloMessage.ResetWaypoints());
		assertThat(waypoints.all()).isEmpty();
	}

	@Test
	void theCombatModuleForbidsRemovingTheHitDelayUnlessTheServerAllowsIt() {
		assertThat(state.forbidsHitDelayRemoval()).isFalse();

		state.apply(settings("combat", true, Map.of("disable-miss-penalty", false)));
		assertThat(state.forbidsHitDelayRemoval()).isTrue();
		state.apply(settings("combat", true, Map.of("disable-miss-penalty", true)));
		assertThat(state.forbidsHitDelayRemoval()).isFalse();
		state.apply(settings("combat", true, Map.of()));
		assertThat(state.forbidsHitDelayRemoval()).isTrue();
		state.apply(settings("combat", false, Map.of()));
		assertThat(state.forbidsHitDelayRemoval()).isFalse();
	}

	@Test
	void namesTheRestrictionsItCannotEnforce() {
		state.apply(settings("server_rule", true, Map.of("disable-shaders", true, "anti-portal-traps", true)));
		assertThat(state.unenforced()).containsExactly("server_rule disable-shaders");

		// The official plugin sends every module it has on; with nothing set, mod_setting asks for nothing.
		state.apply(settings("mod_setting", true, Map.of()));
		assertThat(state.unenforced()).containsExactly("server_rule disable-shaders");
		state.apply(new ApolloMessage.ModuleSettings(
			Map.of("mod_setting", new ApolloMessage.Module(true, Map.of(), true))));
		assertThat(state.unenforced()).containsExactly("mod_setting", "server_rule disable-shaders");
	}

	@Test
	void keepsNothingOfModulesAndOptionsItDoesNotUse() {
		for (int message = 0; message < 200; message++) {
			state.apply(settings("made-up-" + message, true, Map.of("also-made-up", true)));
		}
		state.apply(settings("combat", true, Map.of("disable-miss-penalty", true, "junk-" + 1, true)));

		assertThat(state.remembered()).isEqualTo(2);
	}

	@Test
	void turningApolloOffDropsTheWaypointsButTheServersNoStays() {
		state.apply(settings("combat", true, Map.of()));
		state.apply(settings("waypoint", true, Map.of()));
		state.apply(new ApolloMessage.World("world"));
		state.apply(new ApolloMessage.DisplayWaypoint(KOTH));

		state.withdraw();

		assertThat(waypoints.all()).isEmpty();
		assertThat(state.apply(new ApolloMessage.DisplayWaypoint(KOTH))).isFalse();
		assertThat(state.forbidsHitDelayRemoval()).isTrue();
	}

	@Test
	void closingForgetsEverything() {
		state.apply(settings("combat", true, Map.of()));
		state.apply(settings("waypoint", true, Map.of()));
		state.apply(new ApolloMessage.DisplayWaypoint(KOTH));

		state.close();

		assertThat(waypoints.all()).isEmpty();
		assertThat(state.forbidsHitDelayRemoval()).isFalse();
		assertThat(state.apply(new ApolloMessage.DisplayWaypoint(KOTH))).isFalse();
	}
}
