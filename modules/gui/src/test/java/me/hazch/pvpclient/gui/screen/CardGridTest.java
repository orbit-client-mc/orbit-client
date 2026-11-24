package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CardGridTest {

	@Test
	void fitsFourColumnsInTheDesignWidth() {
		CardGrid grid = CardGrid.of(1216, 10, 240, 16, 168, 4);

		assertThat(grid.columns()).isEqualTo(4);
		assertThat(grid.cardWidth()).isEqualTo(292);
		assertThat(grid.rows()).isEqualTo(3);
		assertThat(grid.contentHeight()).isEqualTo(3 * 168 + 2 * 16);
	}

	@Test
	void placesCardsInReadingOrder() {
		CardGrid grid = CardGrid.of(1216, 10, 240, 16, 168, 4);

		assertThat(grid.x(0)).isZero();
		assertThat(grid.x(1)).isEqualTo(292 + 16);
		assertThat(grid.y(3)).isZero();
		assertThat(grid.x(4)).isZero();
		assertThat(grid.y(4)).isEqualTo(168 + 16);
	}

	@Test
	void dropsToFewerColumnsWhenNarrowButNeverBelowOne() {
		assertThat(CardGrid.of(600, 10, 240, 16, 168, 4).columns()).isEqualTo(2);
		assertThat(CardGrid.of(100, 10, 240, 16, 168, 4).columns()).isEqualTo(1);
		assertThat(CardGrid.of(4000, 10, 240, 16, 168, 4).columns()).isEqualTo(4);
	}

	@Test
	void hasNoHeightWithoutCards() {
		assertThat(CardGrid.of(1216, 0, 240, 16, 168, 4).contentHeight()).isZero();
	}
}
