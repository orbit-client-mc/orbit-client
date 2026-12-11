package me.hazch.pvpclient.performance.culling;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LabelOnlyTest {

	private static final int TICKED = 5;

	@Test
	void anInvisibleUnequippedStandWithNothingElseToShowDrawsOnlyItsLabel() {
		assertThat(LabelOnly.drawsNothingButLabel(TICKED, true, true, false, false)).isTrue();
	}

	@Test
	void aVisibleStandIsDrawnInFull() {
		assertThat(LabelOnly.drawsNothingButLabel(TICKED, false, false, false, false)).isFalse();
	}

	@Test
	void aStandThatIsInvisibleButShownToTheViewerIsDrawnInFull() {
		// A spectator sees invisible things as a faint model.
		assertThat(LabelOnly.drawsNothingButLabel(TICKED, true, false, false, false)).isFalse();
	}

	@Test
	void aStandWearingOrHoldingSomethingIsDrawnInFull() {
		assertThat(LabelOnly.drawsNothingButLabel(TICKED, true, true, false, true)).isFalse();
	}

	@Test
	void aBurningStandIsDrawnInFullBecauseTheFireShowsOnInvisibleThings() {
		assertThat(LabelOnly.drawsNothingButLabel(TICKED, true, true, true, false)).isFalse();
	}

	@Test
	void aStandThatHasNotTickedYetIsDrawnInFullBecauseItsPreviousPositionIsNotSet() {
		assertThat(LabelOnly.drawsNothingButLabel(0, true, true, false, false)).isFalse();
	}

	@Test
	void aLabelOnlyEntityKeepsItsLabelInTheMainView() {
		assertThat(LabelOnly.drawsLabel(false)).isTrue();
	}

	@Test
	void aLabelOnlyEntityDrawsNothingIntoAShadowMap() {
		// Text casts no useful shadow, and drawn there it costs a draw call apiece and puts glyphs in the map.
		assertThat(LabelOnly.drawsLabel(true)).isFalse();
	}
}
