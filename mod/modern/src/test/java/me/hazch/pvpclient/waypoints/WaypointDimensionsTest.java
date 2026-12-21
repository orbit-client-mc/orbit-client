package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WaypointDimensionsTest {

	@Test
	void theVanillaLevelsKeepThe189Numbers() {
		assertThat(WaypointDimensions.of("minecraft:overworld", "minecraft:overworld")).hasValue(0);
		assertThat(WaypointDimensions.of("minecraft:the_nether", "minecraft:the_nether")).hasValue(-1);
		assertThat(WaypointDimensions.of("minecraft:the_end", "minecraft:the_end")).hasValue(1);
	}

	@Test
	void anExtraServerWorldCountsAsTheKindOfDimensionItIs() {
		assertThat(WaypointDimensions.of("minecraft:arena", "minecraft:overworld")).hasValue(0);
		assertThat(WaypointDimensions.of("myserver:world_nether", "minecraft:the_nether")).hasValue(-1);
		assertThat(WaypointDimensions.of("myserver:caves", "minecraft:overworld_caves")).hasValue(0);
	}

	@Test
	void theLevelNameWinsOverItsType() {
		assertThat(WaypointDimensions.of("minecraft:the_end", "minecraft:overworld")).hasValue(1);
	}

	@Test
	void aDimensionOfAnotherKindHasNoNumber() {
		assertThat(WaypointDimensions.of("mod:moon", "mod:moon")).isEmpty();
		assertThat(WaypointDimensions.of("mod:moon", null)).isEmpty();
		assertThat(WaypointDimensions.of(null, null)).isEmpty();
	}
}
