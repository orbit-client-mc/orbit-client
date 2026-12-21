package me.hazch.pvpclient.hud.element;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class HudTextLogicTest {

	private static final int BASE = 0x123456;

	@Test
	void fpsTurnYellowThenRedAsTheyDrop() {
		assertThat(Warnings.fps(144, BASE)).isEqualTo(BASE);
		assertThat(Warnings.fps(60, BASE)).isEqualTo(BASE);
		assertThat(Warnings.fps(59, BASE)).isEqualTo(Warnings.YELLOW);
		assertThat(Warnings.fps(29, BASE)).isEqualTo(Warnings.RED);
	}

	@Test
	void memoryTurnsRedWhenAlmostFull() {
		assertThat(Warnings.memory(840, 1000, BASE)).isEqualTo(BASE);
		assertThat(Warnings.memory(850, 1000, BASE)).isEqualTo(Warnings.RED);
		assertThat(Warnings.memory(5, 0, BASE)).isEqualTo(BASE);
	}

	@Test
	void anEndingEffectBlinksEveryHalfSecond() {
		assertThat(Warnings.ending(201, 0, BASE)).isEqualTo(BASE);
		assertThat(Warnings.ending(200, 0, BASE)).isEqualTo(Warnings.RED);
		assertThat(Warnings.ending(200, 500, BASE)).isEqualTo(BASE);
		assertThat(Warnings.ending(200, 1000, BASE)).isEqualTo(Warnings.RED);
	}

	@Test
	void coordinatesCanDropTheHeightAndJoinIntoOneLine() {
		assertThat(CoordinatesText.lines(10, 64, -3, true, "Norte", "Plains", false, false))
			.containsExactly("XYZ: 10 64 -3", "Norte", "Bioma: Plains");
		assertThat(CoordinatesText.lines(10, 64, -3, false, "", "", false, false)).containsExactly("XZ: 10 -3");
		assertThat(CoordinatesText.lines(10, 64, -3, true, "Norte", "Plains", true, false))
			.containsExactly("XYZ: 10 64 -3 | Norte | Bioma: Plains");
	}

	@Test
	void coordinatesCanShowOnlyTheValues() {
		assertThat(CoordinatesText.lines(0, 44, 0, true, "Sur", "Plains", true, true))
			.containsExactly("0 44 0 | Sur | Plains");
		assertThat(CoordinatesText.lines(0, 44, 0, false, "", "Plains", false, true))
			.containsExactly("0 0", "Plains");
	}

	@Test
	void clockWritesTheDateDayFirst() {
		assertThat(ClockText.date(LocalDate.of(2026, 3, 7))).isEqualTo("07/03/2026");
	}
}
