package me.hazch.pvpclient.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChatGeometryTest {

	/** A 240 pixel high screen puts the chat's bottom at 200; rows are 9 pixels high. */
	private static ChatGeometry chat(double scale, int scroll, int lineCount) {
		return new ChatGeometry(240, scale, 320, 9, 10, scroll, lineCount);
	}

	@Test
	void theLowestRowIsTheNewestLine() {
		assertThat(chat(1, 0, 5).lineAt(10, 199)).isZero();
		assertThat(chat(1, 0, 5).lineAt(10, 191.5)).isZero();
	}

	@Test
	void eachRowUpIsAnOlderLine() {
		assertThat(chat(1, 0, 5).lineAt(10, 190)).isEqualTo(1);
		assertThat(chat(1, 0, 5).lineAt(10, 156)).isEqualTo(4);
	}

	@Test
	void aboveTheOldestLineOrBelowTheChatThereIsNone() {
		assertThat(chat(1, 0, 5).lineAt(10, 155)).isEqualTo(ChatGeometry.NONE);
		assertThat(chat(1, 0, 5).lineAt(10, 200)).isEqualTo(ChatGeometry.NONE);
	}

	@Test
	void theWholeWidthOfTheBackgroundCounts() {
		assertThat(chat(1, 0, 5).lineAt(0, 199)).isZero();
		assertThat(chat(1, 0, 5).lineAt(331, 199)).isZero();
		assertThat(chat(1, 0, 5).lineAt(-1, 199)).isEqualTo(ChatGeometry.NONE);
		assertThat(chat(1, 0, 5).lineAt(332, 199)).isEqualTo(ChatGeometry.NONE);
	}

	@Test
	void scrollingUpShowsOlderLinesInTheSameRows() {
		assertThat(chat(1, 2, 20).lineAt(10, 199)).isEqualTo(2);
		assertThat(chat(1, 2, 20).lineAt(10, 200 - 9 * 9 - 1)).isEqualTo(11);
	}

	@Test
	void onlyAPageOfRowsIsShown() {
		assertThat(chat(1, 0, 20).lineAt(10, 200 - 10 * 9 - 1)).isEqualTo(ChatGeometry.NONE);
	}

	@Test
	void theChatScaleShrinksTheRows() {
		// At half scale the bottom is at 400 scaled pixels, 200 on screen, and a row is 4.5 screen pixels high.
		assertThat(chat(0.5, 0, 5).lineAt(10, 199)).isZero();
		assertThat(chat(0.5, 0, 5).lineAt(10, 195)).isEqualTo(1);
	}
}
