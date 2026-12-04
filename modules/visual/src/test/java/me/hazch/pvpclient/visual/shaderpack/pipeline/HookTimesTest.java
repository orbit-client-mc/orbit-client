package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HookTimesTest {

	private static final long MS = 1_000_000L;

	@Test
	void callsAndTimeAddUpPerHookAndAreShownPerFrame() {
		HookTimes hooks = new HookTimes();
		hooks.add("texture toggles", 1 * MS);
		hooks.add("texture toggles", 3 * MS);
		hooks.add("stage switches", 1 * MS);
		hooks.add("stage switches", 1 * MS);

		String line = hooks.describe(2);

		assertThat(line).contains("texture toggles 1 calls 2.00 ms");
		assertThat(line).contains("stage switches 1 calls 1.00 ms");
	}

	@Test
	void callsPerFrameRoundToTheNearestWhole() {
		HookTimes hooks = new HookTimes();
		for (int i = 0; i < 7; i++) {
			hooks.add("a", MS);
		}

		assertThat(hooks.describe(2)).contains("a 4 calls");
	}

	@Test
	void hooksAreListedInTheOrderTheyFirstRan() {
		HookTimes hooks = new HookTimes();
		hooks.add("second", MS);
		hooks.add("first", MS);
		hooks.add("second", MS);

		String line = hooks.describe(1);

		assertThat(line.indexOf("second")).isLessThan(line.indexOf("first"));
	}

	@Test
	void noFramesCountsAsOneSoNothingDividesByZero() {
		HookTimes hooks = new HookTimes();
		hooks.add("a", 5 * MS);

		assertThat(hooks.describe(0)).contains("a 1 calls 5.00 ms");
	}

	@Test
	void aNegativeTimeCountsAsNothing() {
		HookTimes hooks = new HookTimes();
		hooks.add("a", -5 * MS);

		assertThat(hooks.describe(1)).contains("a 1 calls 0.00 ms");
	}

	@Test
	void nothingRunSaysSoAndResetForgets() {
		HookTimes hooks = new HookTimes();
		assertThat(hooks.describe(1)).contains("none ran");

		hooks.add("a", MS);
		hooks.reset();

		assertThat(hooks.describe(1)).contains("none ran");
	}
}
