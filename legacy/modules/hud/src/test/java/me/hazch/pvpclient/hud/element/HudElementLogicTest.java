package me.hazch.pvpclient.hud.element;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HudElementLogicTest {

	@Test
	void countsOnlyClicksOfTheLastSecond() {
		ClickCounter counter = new ClickCounter();
		counter.click(0);
		counter.click(500);
		counter.click(999);

		assertThat(counter.perSecond(999)).isEqualTo(3);
		assertThat(counter.perSecond(1_200)).isEqualTo(2);
		assertThat(counter.perSecond(5_000)).isZero();
	}

	@Test
	void clickCounterOverwritesTheOldestBeyondCapacity() {
		ClickCounter counter = new ClickCounter();
		for (int i = 0; i < ClickCounter.CAPACITY + 10; i++) {
			counter.click(100);
		}

		assertThat(counter.perSecond(100)).isEqualTo(ClickCounter.CAPACITY);
	}

	@Test
	void durabilityTextInEveryFormat() {
		assertThat(Durability.REMAINING.text(100, 400)).isEqualTo("300");
		assertThat(Durability.PERCENT.text(100, 400)).isEqualTo("75%");
		assertThat(Durability.NONE.text(100, 400)).isEmpty();
		assertThat(Durability.REMAINING.text(500, 400)).isEqualTo("0");
		assertThat(Durability.PERCENT.text(0, 0)).isEmpty();
	}

	@Test
	void durabilityColourGoesFromGreenToRed() {
		assertThat(Durability.color(0, 100) >> 8 & 0xFF).isEqualTo(255);
		assertThat(Durability.color(0, 100) >> 16 & 0xFF).isZero();
		assertThat(Durability.color(100, 100) >> 16 & 0xFF).isEqualTo(255);
		assertThat(Durability.color(100, 100) >> 8 & 0xFF).isZero();
	}

	@Test
	void effectLevelsAreWrittenLikeVanilla() {
		assertThat(Roman.level(0)).isEmpty();
		assertThat(Roman.level(1)).isEqualTo(" II");
		assertThat(Roman.level(9)).isEqualTo(" X");
		assertThat(Roman.level(14)).isEqualTo(" 15");
		assertThat(Roman.level(-1)).isEmpty();
	}

	@Test
	void facingNamesTheAxis() {
		assertThat(Facing.label("NORTH")).isEqualTo("Norte (-Z)");
		assertThat(Facing.label("EAST")).isEqualTo("Este (+X)");
		assertThat(Facing.name("EAST")).isEqualTo("Este");
		assertThat(Facing.name("NORTH")).isEqualTo("Norte");
	}
}
