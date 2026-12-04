package me.hazch.pvpclient.performance.profiler;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class FrameProfilerTest {

	private static final long ONE_SECOND = 1_000_000_000L;

	@Test
	void shortSwapMeansTheCpuIsTheLimit() {
		// 100 frames of 10 ms; 1 ms per frame blocked in the swap.
		Map<String, Long> self = Map.of(
			"root.display_update", 100_000_000L,
			"root.gameRenderer.level.entities", 500_000_000L);

		List<String> lines = FrameProfiler.describe(ONE_SECOND, 100, self, List.of(), List.of());

		assertThat(lines.get(0)).isEqualTo("Perfilador · 100 FPS · 10.00 ms/frame");
		assertThat(lines.get(1)).contains("1.00 ms (10%)").endsWith("límite: CPU");
		assertThat(lines).contains("   5.00  gameRenderer.level.entities");
	}

	@Test
	void longSwapMeansTheGpuIsTheLimit() {
		Map<String, Long> self = Map.of("root.display_update", 600_000_000L);

		List<String> lines = FrameProfiler.describe(ONE_SECOND, 100, self, List.of(), List.of());

		assertThat(lines.get(1)).endsWith("límite: GPU");
	}

	@Test
	void entitiesAreShownPerFrame() {
		List<EntityTimes.Entry> entities = List.of(new EntityTimes.Entry("OtherPlayerEntity", 200_000_000L, 5_800));

		List<String> lines = FrameProfiler.describe(ONE_SECOND, 100, Map.of(), entities, List.of());

		assertThat(lines).contains("   2.00  OtherPlayerEntity ×58");
	}

	@Test
	void partsAreShownPerFrameUnderTheirOwnHeading() {
		List<EntityTimes.Entry> parts = List.of(
			new EntityTimes.Entry("modelo", 150_000_000L, 4_700),
			new EntityTimes.Entry("chat", 100_000_000L, 100));

		List<String> lines = FrameProfiler.describe(ONE_SECOND, 100, Map.of(), List.of(), parts);

		assertThat(lines).containsSubsequence("Partes (ms/frame, cantidad):", "   1.50  modelo ×47", "   1.00  chat ×1");
	}

	@Test
	void theHeadingOfPartsIsOmittedWhenThereAreNone() {
		List<String> lines = FrameProfiler.describe(ONE_SECOND, 100, Map.of(), List.of(), List.of());

		assertThat(lines).noneMatch(line -> line.startsWith("Partes"));
	}
}
