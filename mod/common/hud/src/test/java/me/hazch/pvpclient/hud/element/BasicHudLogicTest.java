package me.hazch.pvpclient.hud.element;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class BasicHudLogicTest {

	private static final long MEBIBYTE = 1024L * 1024L;

	@Test
	void tallyAddsTheSizeOfEveryMatchingSlot() {
		String[] slots = {"gap:3", null, "pearl:16", "gap:5"};

		int total = ItemTally.count(slots, slot -> slot.startsWith("gap"), slot -> Integer.parseInt(slot.split(":")[1]));

		assertThat(total).isEqualTo(8);
	}

	@Test
	void tallyIsZeroWhenNothingMatches() {
		String[] slots = {null, "pearl:16"};

		assertThat(ItemTally.count(slots, slot -> slot.startsWith("gap"), slot -> 1)).isZero();
	}

	@Test
	void tallyOfAListAddsTheSizeOfEveryMatchingSlot() {
		List<String> slots = Arrays.asList("gap:3", null, "pearl:16", "gap:5");

		int total = ItemTally.count(slots, slot -> slot.startsWith("gap"), slot -> Integer.parseInt(slot.split(":")[1]));

		assertThat(total).isEqualTo(8);
	}

	@Test
	void clockWrites24HourTime() {
		assertThat(ClockText.of(LocalTime.of(21, 5, 9), ClockText.Format.H24, false)).isEqualTo("21:05");
	}

	@Test
	void clockWrites12HourTimeWithSeconds() {
		assertThat(ClockText.of(LocalTime.of(21, 5, 9), ClockText.Format.H12, true)).isEqualTo("9:05:09 PM");
	}

	@Test
	void clockWritesMidnightAsTwelve() {
		assertThat(ClockText.of(LocalTime.MIDNIGHT, ClockText.Format.H12, false)).isEqualTo("12:00 AM");
	}

	@Test
	void memoryShowsUsedAndMaximumInMebibytes() {
		assertThat(MemoryText.of(812 * MEBIBYTE, 2048 * MEBIBYTE, MemoryText.Format.AMOUNT))
			.isEqualTo("RAM 812/2048 MB");
	}

	@Test
	void memoryShowsThePercentageUsed() {
		assertThat(MemoryText.of(512 * MEBIBYTE, 2048 * MEBIBYTE, MemoryText.Format.PERCENT)).isEqualTo("RAM 25 %");
	}

	@Test
	void memoryPercentageIsZeroWithoutAMaximum() {
		assertThat(MemoryText.of(MEBIBYTE, 0, MemoryText.Format.PERCENT)).isEqualTo("RAM 0 %");
	}
}
