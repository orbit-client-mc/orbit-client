package me.hazch.pvpclient.core.startup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StartupTimesTest {

	private static final long MS = 1_000_000;

	@Test
	void saysWhenTheClientLoadedHowLongItTookAndWhenTheTitleScreenCame() {
		StartupTimes times = new StartupTimes();

		times.clientLoaded(2300, 180 * MS);

		assertThat(times.report(9840)).isEqualTo(
			"Startup: title screen 9840 ms after Java started; PvPClient began at 2300 ms and loaded in 180 ms");
	}

	@Test
	void namesTheSlowestModulesFirstAndOnlyAFew() {
		StartupTimes times = new StartupTimes();
		times.module("chat", MS);
		times.module("visual", 40 * MS);
		times.module("tab", 2 * MS);
		times.module("gui", 22 * MS);
		times.module("hud", 10 * MS);
		times.module("pvp", 3 * MS);
		times.module("apollo", 4 * MS);
		times.clientLoaded(2300, 180 * MS);

		assertThat(times.report(9840)).endsWith("; slowest modules: visual 40 ms, gui 22 ms, hud 10 ms, apollo 4 ms, pvp 3 ms");
	}
}
