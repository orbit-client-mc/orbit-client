package me.hazch.pvpclient.window;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WindowStateTest {

	private static final WindowState FRAMED = new WindowState(1280, 720, false);

	@Test
	void remembersTheSizeOfAFramedWindow() {
		assertThat(FRAMED.seen(false, false, 1600, 900)).isEqualTo(new WindowState(1600, 900, false));
	}

	@Test
	void keepsTheFramedSizeWhileMaximized() {
		// The window reports the maximized size; restoring that would cover the screen without being maximized.
		assertThat(FRAMED.seen(true, false, 1920, 1009)).isEqualTo(new WindowState(1280, 720, true));
	}

	@Test
	void forgetsMaximizedOnceTheWindowIsRestored() {
		assertThat(FRAMED.seen(true, false, 1920, 1009).seen(false, false, 1280, 720)).isEqualTo(FRAMED);
	}

	@Test
	void ignoresAMinimizedFullscreenOrBorderlessWindow() {
		WindowState maximized = new WindowState(1280, 720, true);

		assertThat(maximized.seen(false, true, 1920, 1080)).isEqualTo(maximized);
		assertThat(maximized.seen(true, true, 160, 28)).isEqualTo(maximized);
	}

	@Test
	void ignoresAWindowWithoutASize() {
		assertThat(FRAMED.seen(false, false, 0, 720)).isEqualTo(FRAMED);
		assertThat(FRAMED.seen(false, false, 1280, 0)).isEqualTo(FRAMED);
	}

	@Test
	void keepsTheSizeWithinSaneLimits() {
		assertThat(new WindowState(1, 1, false)).isEqualTo(new WindowState(320, 240, false));
		assertThat(new WindowState(100_000, 100_000, true)).isEqualTo(new WindowState(16_384, 16_384, true));
	}
}
