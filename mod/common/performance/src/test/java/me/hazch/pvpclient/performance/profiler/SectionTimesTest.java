package me.hazch.pvpclient.performance.profiler;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class SectionTimesTest {

	@Test
	void selfTimeExcludesTimeSpentInChildren() {
		Map<String, Long> totals = Map.of(
			"root", 100L,
			"root.gameRenderer", 80L,
			"root.gameRenderer.level", 60L,
			"root.gameRenderer.level.entities", 40L,
			"root.gameRenderer.level.terrain", 15L);

		Map<String, Long> self = SectionTimes.selfTimes(totals);

		assertThat(self).containsEntry("root", 20L)
			.containsEntry("root.gameRenderer", 20L)
			.containsEntry("root.gameRenderer.level", 5L)
			.containsEntry("root.gameRenderer.level.entities", 40L)
			.containsEntry("root.gameRenderer.level.terrain", 15L);
	}

	@Test
	void deltaOnlyCountsTimeSinceThePreviousSnapshot() {
		Map<String, Long> previous = Map.of("root", 100L, "root.tick", 30L);
		Map<String, Long> current = Map.of("root", 250L, "root.tick", 30L, "root.sound", 5L);

		assertThat(SectionTimes.delta(previous, current))
			.containsEntry("root", 150L)
			.containsEntry("root.sound", 5L)
			.doesNotContainKey("root.tick");
	}

	@Test
	void topReturnsTheMostExpensiveSectionsPerFrameWithoutRootPrefix() {
		Map<String, Long> self = Map.of(
			"root.gameRenderer.level.entities", 4_000_000L,
			"root.gameRenderer.level.terrain", 2_000_000L,
			"root.gameRenderer.gui", 1_000_000L,
			"root.sound", 10_000L);

		List<SectionTimes.Section> top = SectionTimes.top(self, 2, 2);

		assertThat(top).containsExactly(
			new SectionTimes.Section("gameRenderer.level.entities", 2_000_000L),
			new SectionTimes.Section("gameRenderer.level.terrain", 1_000_000L));
	}

	@Test
	void sectionNamedLikeAPrefixIsNotTreatedAsParent() {
		Map<String, Long> totals = Map.of("root.tick", 10L, "root.ticks", 7L);

		assertThat(SectionTimes.selfTimes(totals)).containsEntry("root.tick", 10L);
	}
}
