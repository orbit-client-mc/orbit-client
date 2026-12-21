package me.hazch.pvpclient.scoreboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class SidebarRowsTest {

	@Test
	void listsTheHighestScoreFirst() {
		List<String> ascending = List.of("low", "mid", "high");

		assertThat(SidebarRows.visible(ascending, owner -> owner)).containsExactly("high", "mid", "low");
	}

	@Test
	void dropsOwnersThatStartWithAHash() {
		List<String> ascending = List.of("#hidden", "shown");

		assertThat(SidebarRows.visible(ascending, owner -> owner)).containsExactly("shown");
	}

	@Test
	void dropsScoresWithoutAnOwner() {
		List<String> ascending = List.of("a", "b");

		assertThat(SidebarRows.visible(ascending, owner -> "a".equals(owner) ? null : owner)).containsExactly("b");
	}

	@Test
	void keepsTheFifteenHighest() {
		List<String> ascending = IntStream.rangeClosed(1, 20).mapToObj(String::valueOf).toList();

		List<String> visible = SidebarRows.visible(ascending, owner -> owner);

		assertThat(visible).hasSize(SidebarRows.MAX).first().isEqualTo("20");
		assertThat(visible).last().isEqualTo("6");
	}

	private record Score(String owner, int value) {
	}

	@Test
	void ranksUnsortedScoresHighestFirst() {
		List<Score> scores = List.of(new Score("mid", 2), new Score("high", 3), new Score("low", 1));

		assertThat(SidebarRows.ranked(scores, Score::owner, Score::value)).extracting(Score::owner)
			.containsExactly("high", "mid", "low");
	}

	@Test
	void ranksTiesByOwnerIgnoringCase() {
		List<Score> scores = List.of(new Score("bob", 5), new Score("Carl", 5), new Score("Alice", 5));

		assertThat(SidebarRows.ranked(scores, Score::owner, Score::value)).extracting(Score::owner)
			.containsExactly("Alice", "bob", "Carl");
	}

	@Test
	void rankingDropsHiddenAndOwnerlessScores() {
		List<Score> scores = List.of(new Score("#hidden", 9), new Score(null, 8), new Score("shown", 1));

		assertThat(SidebarRows.ranked(scores, Score::owner, Score::value)).extracting(Score::owner)
			.containsExactly("shown");
	}

	@Test
	void rankingKeepsTheFifteenHighest() {
		List<Score> scores = IntStream.rangeClosed(1, 20).mapToObj(i -> new Score("p" + i, i)).toList();

		List<Score> ranked = SidebarRows.ranked(scores, Score::owner, Score::value);

		assertThat(ranked).hasSize(SidebarRows.MAX).first().extracting(Score::value).isEqualTo(20);
		assertThat(ranked).last().extracting(Score::value).isEqualTo(6);
	}
}
