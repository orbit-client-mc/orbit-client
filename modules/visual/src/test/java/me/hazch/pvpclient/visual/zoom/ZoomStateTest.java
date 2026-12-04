package me.hazch.pvpclient.visual.zoom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class ZoomStateTest {

	private static final long MS = 1_000_000L;

	@Test
	void withoutAnimationTheZoomIsImmediate() {
		ZoomState zoom = new ZoomState();

		zoom.update(true, 4, false, 0);

		assertThat(zoom.fovMultiplier()).isEqualTo(0.25F);
		zoom.update(false, 4, false, 16 * MS);
		assertThat(zoom.fovMultiplier()).isEqualTo(1.0F);
		assertThat(zoom.active()).isFalse();
	}

	@Test
	void smoothZoomEasesInAndSettlesWithinASecond() {
		ZoomState zoom = new ZoomState();
		zoom.update(true, 4, true, 0);

		zoom.update(true, 4, true, 16 * MS);
		float early = zoom.magnification();
		for (long t = 32; t <= 800; t += 16) {
			zoom.update(true, 4, true, t * MS);
		}

		assertThat(early).isBetween(1.0F, 4.0F);
		assertThat(zoom.magnification()).isEqualTo(4.0F);
	}

	@Test
	void staysActiveWhileEasingBackOut() {
		ZoomState zoom = new ZoomState();
		zoom.update(true, 4, false, 0);

		zoom.update(false, 4, true, 16 * MS);

		assertThat(zoom.held()).isFalse();
		assertThat(zoom.active()).isTrue();
		assertThat(zoom.magnification()).isBetween(1.0F, 4.0F);
	}

	@Test
	void wheelChangesTheZoomOnlyWhileHeldAndWithinLimits() {
		ZoomState zoom = new ZoomState();
		zoom.scroll(1);
		zoom.update(false, 4, false, 0);
		assertThat(zoom.magnification()).isEqualTo(1.0F);

		zoom.update(true, 4, false, MS);
		zoom.scroll(1);
		zoom.update(true, 4, false, 2 * MS);
		assertThat(zoom.magnification()).isCloseTo(4.6F, within(1.0E-4F));

		for (int i = 0; i < 100; i++) {
			zoom.scroll(-1);
		}
		zoom.update(true, 4, false, 3 * MS);
		assertThat(zoom.magnification()).isEqualTo(ZoomState.MIN_FACTOR);
	}

	@Test
	void eachPressStartsFromTheConfiguredFactor() {
		ZoomState zoom = new ZoomState();
		zoom.update(true, 4, false, 0);
		zoom.scroll(3);
		zoom.update(false, 4, false, MS);

		zoom.update(true, 4, false, 2 * MS);

		assertThat(zoom.magnification()).isEqualTo(4.0F);
	}

	@Test
	void aLongHitchDoesNotSnapTheAnimation() {
		ZoomState zoom = new ZoomState();
		zoom.update(true, 4, true, 0);

		zoom.update(true, 4, true, 5_000 * MS);

		assertThat(zoom.magnification()).isLessThan(4.0F);
	}
}
