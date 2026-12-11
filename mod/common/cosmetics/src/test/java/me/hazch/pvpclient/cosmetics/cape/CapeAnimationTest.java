package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CapeAnimationTest {

	private final CapeAnimation animation = new CapeAnimation(new int[] {100, 50, 200});

	@Test
	void eachFrameLastsItsOwnDelay() {
		assertThat(animation.frameAt(0)).isZero();
		assertThat(animation.frameAt(99)).isZero();
		assertThat(animation.frameAt(100)).isEqualTo(1);
		assertThat(animation.frameAt(149)).isEqualTo(1);
		assertThat(animation.frameAt(150)).isEqualTo(2);
		assertThat(animation.frameAt(349)).isEqualTo(2);
	}

	@Test
	void itStartsOverAfterTheLastFrame() {
		assertThat(animation.frameAt(350)).isZero();
		assertThat(animation.frameAt(350L * 1_000_000 + 120)).isEqualTo(1);
	}

	@Test
	void aClockThatReadsBelowZeroStillGivesAFrame() {
		assertThat(animation.frameAt(-1)).isEqualTo(2);
	}

	@Test
	void aStillImageIsAlwaysItsOnlyFrame() {
		assertThat(new CapeAnimation(new int[] {0}).frameAt(123_456)).isZero();
	}
}
