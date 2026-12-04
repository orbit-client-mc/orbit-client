package me.hazch.pvpclient.performance.texture;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class SpriteRegionsTest {

	/** Two regions: [0.0, 0.25] x [0.0, 0.25] and [0.5, 0.75] x [0.5, 0.75]. */
	private static final float[] REGIONS = {0.0F, 0.25F, 0.0F, 0.25F, 0.5F, 0.75F, 0.5F, 0.75F};

	/** A baked quad whose four vertices sit at the corners of a texture rectangle. */
	private static int[] quad(float u0, float v0, float u1, float v1) {
		int[] vertices = new int[28];
		float[][] corners = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
		for (int i = 0; i < 4; i++) {
			vertices[i * 7 + 4] = Float.floatToRawIntBits(corners[i][0]);
			vertices[i * 7 + 5] = Float.floatToRawIntBits(corners[i][1]);
		}
		return vertices;
	}

	@Test
	void aQuadBelongsToTheRegionHoldingItsCentre() {
		int[] hit = SpriteRegions.sampled(REGIONS, List.of(quad(0.55F, 0.55F, 0.7F, 0.7F)));

		assertThat(hit).containsExactly(1);
	}

	@Test
	void everySampledRegionIsListedOnceInOrder() {
		List<int[]> quads = List.of(quad(0.6F, 0.6F, 0.7F, 0.7F), quad(0.01F, 0.01F, 0.1F, 0.1F), quad(0.6F, 0.6F, 0.65F, 0.65F));

		assertThat(SpriteRegions.sampled(REGIONS, quads)).containsExactly(0, 1);
	}

	@Test
	void aQuadOutsideEveryRegionSamplesNone() {
		assertThat(SpriteRegions.sampled(REGIONS, List.of(quad(0.3F, 0.3F, 0.4F, 0.4F)))).isEmpty();
	}

	@Test
	void noRegionsOrNoQuadsMeanNothingIsSampled() {
		assertThat(SpriteRegions.sampled(new float[0], List.of(quad(0.1F, 0.1F, 0.2F, 0.2F)))).isEmpty();
		assertThat(SpriteRegions.sampled(REGIONS, List.of())).isEmpty();
	}

	@Test
	void aTruncatedQuadIsSkipped() {
		assertThat(SpriteRegions.sampled(REGIONS, List.of(new int[10]))).isEmpty();
	}

	@Test
	void aRegionsEdgesCount() {
		assertThat(SpriteRegions.sampled(REGIONS, List.of(quad(0.25F, 0.25F, 0.25F, 0.25F)))).containsExactly(0);
	}
}
