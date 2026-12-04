package me.hazch.pvpclient.visual.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class PostMathTest {

	private static final long FRAME_60 = 1_000_000_000L / 60;
	private static final long FRAME_240 = 1_000_000_000L / 240;

	@Test
	void retentionAtSixtyFpsFollowsTheStrength() {
		assertThat(PostMath.retention(50, FRAME_60)).isCloseTo(0.45F, within(1.0E-3F));
		assertThat(PostMath.retention(100, FRAME_60)).isCloseTo(0.9F, within(1.0E-3F));
	}

	@Test
	void theTrailLastsTheSameTimeAtAnyFrameRate() {
		float at60 = PostMath.retention(40, FRAME_60);
		float at240 = PostMath.retention(40, FRAME_240);

		assertThat(at240).isGreaterThan(at60);
		assertThat((float) Math.pow(at240, 4)).isCloseTo(at60, within(1.0E-3F));
	}

	@Test
	void strengthAndFrameTimeAreClamped() {
		assertThat(PostMath.retention(0, FRAME_60)).isZero();
		assertThat(PostMath.retention(500, FRAME_60)).isEqualTo(PostMath.retention(100, FRAME_60));
		assertThat(PostMath.retention(50, 0)).isBetween(0.0F, 1.0F);
		assertThat(PostMath.retention(50, 10_000_000_000L)).isEqualTo(PostMath.retention(50, 100_000_000L));
	}

	@Test
	void halfSizeIsNeverZero() {
		assertThat(PostMath.half(1920)).isEqualTo(960);
		assertThat(PostMath.half(1)).isEqualTo(1);
	}

	@Test
	void fractionIsClamped() {
		assertThat(PostMath.fraction(75)).isEqualTo(0.75F);
		assertThat(PostMath.fraction(-5)).isZero();
		assertThat(PostMath.fraction(150)).isEqualTo(1.0F);
	}
}
