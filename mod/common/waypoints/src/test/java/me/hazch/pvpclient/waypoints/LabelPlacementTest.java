package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class LabelPlacementTest {

	@Test
	void aNearbyPointIsDrawnWhereItIs() {
		LabelPlacement placed = LabelPlacement.of(30, 0, 40, 128, 1.0);

		assertThat(placed.x()).isEqualTo(30);
		assertThat(placed.z()).isEqualTo(40);
		assertThat(placed.distance()).isEqualTo(50);
	}

	@Test
	void aFarPointIsPulledAlongTheSameLineOfSightAndKeepsItsRealDistance() {
		LabelPlacement placed = LabelPlacement.of(600, 0, 800, 100, 1.0);

		assertThat(placed.x()).isCloseTo(60, within(1.0e-9));
		assertThat(placed.z()).isCloseTo(80, within(1.0e-9));
		assertThat(placed.distance()).isEqualTo(1000);
	}

	@Test
	void theSizeOnScreenDoesNotDependOnTheDistance() {
		LabelPlacement near = LabelPlacement.of(0, 0, 20, 100, 1.0);
		LabelPlacement far = LabelPlacement.of(0, 0, 5000, 100, 1.0);

		// Size over drawn distance is the angle it covers.
		assertThat(near.scale() / 20).isCloseTo(far.scale() / 100, within(1.0e-7F));
	}

	@Test
	void standingOnItStillGivesAVisibleLabelAndTheSizeSettingMultiplies() {
		assertThat(LabelPlacement.of(0, 0, 0, 100, 1.0).scale()).isPositive();
		assertThat(LabelPlacement.of(0, 0, 20, 100, 2.0).scale())
			.isCloseTo(2 * LabelPlacement.of(0, 0, 20, 100, 1.0).scale(), within(1.0e-7F));
	}
}
