package me.hazch.pvpclient.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class ChatStackerTest {

	private final ChatStacker<Object, String> stacker = new ChatStacker<>();
	private final Object newest = new Object();

	@Test
	void theFirstMessageIsNotARepeat() {
		assertThat(stacker.repeats("hola", newest)).isFalse();
	}

	@Test
	void theSameTextRightAfterIsARepeat() {
		stacker.remember("hola", newest, List.of("hola"));

		assertThat(stacker.repeats("hola", newest)).isTrue();
		assertThat(stacker.nextCount()).isEqualTo(2);
	}

	@Test
	void theCountGrowsWithEveryRepeat() {
		stacker.remember("hola", newest, List.of("hola"));
		stacker.remember("hola", newest, List.of("hola (x2)"));

		assertThat(stacker.nextCount()).isEqualTo(3);
	}

	@Test
	void anotherTextStartsOver() {
		stacker.remember("hola", newest, List.of("hola"));
		stacker.remember("adios", newest, List.of("adios"));

		assertThat(stacker.repeats("hola", newest)).isFalse();
		assertThat(stacker.nextCount()).isEqualTo(2);
	}

	@Test
	void aMessageAddedInBetweenBreaksTheRun() {
		stacker.remember("hola", newest, List.of("hola"));

		assertThat(stacker.repeats("hola", new Object())).isFalse();
	}

	@Test
	void blankLinesAreNeverStackedSoSpacingSurvives() {
		stacker.remember("   ", newest, List.of("   "));

		assertThat(stacker.repeats("   ", newest)).isFalse();
	}

	@Test
	void forgettingEndsTheRun() {
		stacker.remember("hola", newest, List.of("hola"));

		stacker.forget();

		assertThat(stacker.repeats("hola", newest)).isFalse();
		assertThat(stacker.lines()).isEmpty();
	}

	@Test
	void remembersTheDrawnLinesOfTheLastMessage() {
		stacker.remember("hola", newest, List.of("linea 2", "linea 1"));

		assertThat(stacker.lines()).containsExactly("linea 2", "linea 1");
	}
}
