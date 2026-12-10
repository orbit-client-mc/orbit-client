package me.hazch.pvpclient.visual;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TooltipScrollTest {
	private static final int SCREEN = 200;
	private static final int TALL = 394;
	/** What a tall tooltip sticks out by, with the margin above and below: 394 + 6 - 200. */
	private static final int EXCESS = 200;
	/** Where the game puts a tooltip it cannot fit: above the screen. */
	private static final int CUT_TOP = SCREEN - TALL - 3;
	private static final Object ITEM = new HoveredItem(0, 1, "Drill");
	private static final Object OTHER_ITEM = new HoveredItem(0, 1, "Sword");

	private final TooltipScroll scroll = new TooltipScroll();

	private TooltipScroll.Placement frame(Object item, int height) {
		scroll.hover(item);
		return scroll.place(height, SCREEN, CUT_TOP);
	}

	@Test
	void aTooltipThatFitsStaysWhereTheGamePutIt() {
		scroll.hover(ITEM);

		TooltipScroll.Placement placement = scroll.place(100, SCREEN, 42);

		assertThat(placement.top()).isEqualTo(42);
		assertThat(placement.hasBar()).isFalse();
		assertThat(scroll.scroll(ITEM, -1)).isFalse();
	}

	@Test
	void aTallTooltipStartsAtTheTopOfTheScreen() {
		TooltipScroll.Placement placement = frame(ITEM, TALL);

		assertThat(placement.top()).isEqualTo(TooltipScroll.MARGIN);
		assertThat(placement.hasBar()).isTrue();
	}

	@Test
	void theWheelDownShowsWhatIsBelow() {
		frame(ITEM, TALL);

		boolean taken = scroll.scroll(ITEM, -1);

		assertThat(taken).isTrue();
		assertThat(frame(ITEM, TALL).top()).isEqualTo(TooltipScroll.MARGIN - TooltipScroll.STEP);
	}

	@Test
	void itStopsWithTheLastLineAtTheBottom() {
		frame(ITEM, TALL);

		scroll.scroll(ITEM, -100);

		assertThat(frame(ITEM, TALL).top()).isEqualTo(TooltipScroll.MARGIN - EXCESS);
	}

	@Test
	void theWheelUpStopsAtTheTopAndIsStillTaken() {
		frame(ITEM, TALL);

		boolean taken = scroll.scroll(ITEM, 5);

		assertThat(taken).isTrue();
		assertThat(frame(ITEM, TALL).top()).isEqualTo(TooltipScroll.MARGIN);
	}

	@Test
	void smallTouchpadStepsAddUp() {
		frame(ITEM, TALL);

		for (int i = 0; i < 10; i++) {
			scroll.scroll(ITEM, -0.1);
		}

		assertThat(frame(ITEM, TALL).top()).isEqualTo(TooltipScroll.MARGIN - TooltipScroll.STEP);
	}

	@Test
	void anotherItemStartsAtTheTop() {
		frame(ITEM, TALL);
		scroll.scroll(ITEM, -2);

		assertThat(frame(OTHER_ITEM, TALL).top()).isEqualTo(TooltipScroll.MARGIN);
	}

	@Test
	void leavingTheItemForgetsHowFarItWas() {
		frame(ITEM, TALL);
		scroll.scroll(ITEM, -2);

		scroll.hover(null);

		assertThat(scroll.scroll(ITEM, -1)).isFalse();
		assertThat(frame(ITEM, TALL).top()).isEqualTo(TooltipScroll.MARGIN);
	}

	@Test
	void aTooltipThatShrinksDoesNotStayPastItsEnd() {
		frame(ITEM, TALL);
		scroll.scroll(ITEM, -100);

		assertThat(frame(ITEM, 244).top()).isEqualTo(TooltipScroll.MARGIN - 50);
	}

	@Test
	void theSameItemSeenOnTheNextFrameKeepsItsPlace() {
		frame(new HoveredItem(0, 1, "Drill"), TALL);
		scroll.scroll(new HoveredItem(0, 1, "Drill"), -1);

		TooltipScroll.Placement placement = frame(new HoveredItem(0, 1, "Drill"), TALL);

		assertThat(placement.top()).isEqualTo(TooltipScroll.MARGIN - TooltipScroll.STEP);
	}

	@Test
	void theTallestTooltipTheGameShowsWholeIsLeftAlone() {
		scroll.hover(ITEM);

		TooltipScroll.Placement placement = scroll.place(SCREEN - 6, SCREEN, 3);

		assertThat(placement.top()).isEqualTo(3);
		assertThat(placement.hasBar()).isFalse();
		assertThat(scroll.scroll(ITEM, -1)).isFalse();
	}

	@Test
	void aTallTooltipThatIsNotAnItemOnlyStartsAtTheTop() {
		TooltipScroll.Placement placement = scroll.place(TALL, SCREEN, CUT_TOP);

		assertThat(placement.top()).isEqualTo(TooltipScroll.MARGIN);
		assertThat(placement.hasBar()).isFalse();
		assertThat(scroll.scroll(ITEM, -1)).isFalse();
	}

	@Test
	void onlyTheTooltipRightAfterTheItemIsTakenForItsOwn() {
		frame(ITEM, TALL);
		scroll.scroll(ITEM, -2);

		scroll.place(30, SCREEN, 10);

		assertThat(scroll.scroll(ITEM, -1)).isTrue();
	}

	@Test
	void aSidewaysWheelIsLeftAlone() {
		frame(ITEM, TALL);

		assertThat(scroll.scroll(ITEM, 0)).isFalse();
	}

	@Test
	void theBarGoesFromTheTopToTheBottomOfItsTrack() {
		TooltipScroll.Placement start = frame(ITEM, TALL);
		scroll.scroll(ITEM, -100);
		TooltipScroll.Placement end = frame(ITEM, TALL);

		assertThat(start.barTop()).isEqualTo(TooltipScroll.MARGIN);
		assertThat(end.barBottom()).isEqualTo(SCREEN - TooltipScroll.MARGIN);
		// Half of the tooltip is in view, so the bar is half of the track.
		assertThat(start.barBottom() - start.barTop()).isEqualTo((SCREEN - 2 * TooltipScroll.MARGIN) / 2);
		assertThat(end.barBottom() - end.barTop()).isEqualTo(start.barBottom() - start.barTop());
	}
}
