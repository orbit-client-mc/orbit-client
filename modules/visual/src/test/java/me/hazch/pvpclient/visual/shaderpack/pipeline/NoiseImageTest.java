package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class NoiseImageTest {

	@Test
	void hasFourBytesForEveryPixelOfTheSquare() {
		assertThat(NoiseImage.bytes(128)).hasSize(128 * 128 * 4);
	}

	@Test
	void isTheSameEveryTimeItIsMade() {
		assertThat(NoiseImage.bytes(64)).isEqualTo(NoiseImage.bytes(64));
	}

	@Test
	void isSpreadOverTheWholeRangeRatherThanFlat() {
		byte[] pixels = NoiseImage.bytes(128);

		double sum = 0;
		int min = 255;
		int max = 0;
		for (byte value : pixels) {
			int unsigned = value & 0xFF;
			sum += unsigned;
			min = Math.min(min, unsigned);
			max = Math.max(max, unsigned);
		}

		assertThat(sum / pixels.length).isCloseTo(127.5, within(2.0));
		assertThat(min).isLessThan(8);
		assertThat(max).isGreaterThan(247);
	}

	@Test
	void theSizeAPackAsksForIsKeptWithinWhatIsAllowed() {
		assertThat(NoiseImage.clampResolution(0)).isEqualTo(NoiseImage.MIN_RESOLUTION);
		assertThat(NoiseImage.clampResolution(-5)).isEqualTo(NoiseImage.MIN_RESOLUTION);
		assertThat(NoiseImage.clampResolution(256)).isEqualTo(256);
		assertThat(NoiseImage.clampResolution(1_000_000)).isEqualTo(NoiseImage.MAX_RESOLUTION);
		assertThat(NoiseImage.bytes(1_000_000)).hasSize(NoiseImage.MAX_RESOLUTION * NoiseImage.MAX_RESOLUTION * 4);
	}
}
