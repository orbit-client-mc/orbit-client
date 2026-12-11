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
}
