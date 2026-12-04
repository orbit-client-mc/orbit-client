package me.hazch.pvpclient.gui.render;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClipAreaTest {

	@Test
	void atScaleOneThePixelsAreKept() {
		assertThat(ClipArea.of(10, 20, 30, 40, 1)).isEqualTo(new ClipArea(10, 20, 40, 60));
	}

	@Test
	void growsOutwardsSoThatNothingInsideIsCut() {
		assertThat(ClipArea.of(10, 11, 30, 31, 4)).isEqualTo(new ClipArea(2, 2, 10, 11));
	}

	@Test
	void anEmptyRectangleStaysEmpty() {
		assertThat(ClipArea.of(8, 8, 0, -5, 4)).isEqualTo(new ClipArea(2, 2, 2, 2));
	}
}
