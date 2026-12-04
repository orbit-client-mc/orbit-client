package me.hazch.pvpclient.performance.profiler;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReloadTimesTest {

	@Test
	void stagesAreListedInTheirOrderInMilliseconds() {
		Map<ReloadTimes.Stage, Long> nanos = new EnumMap<>(ReloadTimes.Stage.class);
		nanos.put(ReloadTimes.Stage.SOUNDS, 2_400_000L);
		nanos.put(ReloadTimes.Stage.MODELS, 1_500_000_000L);
		assertThat(ReloadTimes.describe(nanos)).isEqualTo("modelos (total) 1500 ms, sonidos 2 ms");
	}

	@Test
	void timesOutsideAReloadAreIgnored() {
		ReloadTimes.add(ReloadTimes.Stage.SOUNDS, 5_000_000L);
		ReloadTimes.begin();
		ReloadTimes.add(ReloadTimes.Stage.MIPMAPS, 1_000_000L);
		ReloadTimes.end(1_000_000L);
		assertThat(ReloadTimes.describe(new EnumMap<>(ReloadTimes.Stage.class))).isEmpty();
	}
}
