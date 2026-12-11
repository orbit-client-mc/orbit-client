package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChoiceGridTest {

	@Test
	void fitsAsManyColumnsAsTheWidestChoiceAllows() {
		ChoiceGrid grid = ChoiceGrid.of(12, 90, 400);

		assertThat(grid.columns()).isEqualTo(4);
		assertThat(grid.rows()).isEqualTo(3);
	}

	@Test
	void startsAnotherRowForTheRemainder() {
		assertThat(ChoiceGrid.of(9, 90, 400).rows()).isEqualTo(3);
	}

	@Test
	void keepsOneColumnWhenNotEvenOneChoiceFits() {
		ChoiceGrid grid = ChoiceGrid.of(3, 500, 400);

		assertThat(grid.columns()).isEqualTo(1);
		assertThat(grid.rows()).isEqualTo(3);
	}
}
