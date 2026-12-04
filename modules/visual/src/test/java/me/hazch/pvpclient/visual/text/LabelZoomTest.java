package me.hazch.pvpclient.visual.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LabelZoomTest {

	@Test
	void keepsVanillaSizeUpToTheStartDistance() {
		assertThat(LabelZoom.factor(3.0, 10, 150)).isEqualTo(1.0F);
		assertThat(LabelZoom.factor(10.0, 10, 150)).isEqualTo(1.0F);
	}

	@Test
	void growsInProportionToDistanceBeyondTheStart() {
		assertThat(LabelZoom.factor(12.0, 10, 200)).isEqualTo(1.2F);
		assertThat(LabelZoom.factor(15.0, 10, 200)).isEqualTo(1.5F);
	}

	@Test
	void neverExceedsTheCeiling() {
		assertThat(LabelZoom.factor(80.0, 10, 150)).isEqualTo(1.5F);
	}

	@Test
	void ceilingBelowVanillaDoesNotShrinkLabels() {
		assertThat(LabelZoom.factor(40.0, 10, 50)).isEqualTo(1.0F);
	}

	@Test
	void invalidStartDistanceLeavesLabelsAlone() {
		assertThat(LabelZoom.factor(40.0, 0, 150)).isEqualTo(1.0F);
	}
}
