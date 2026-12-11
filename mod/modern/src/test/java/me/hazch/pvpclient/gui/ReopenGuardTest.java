package me.hazch.pvpclient.gui;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReopenGuardTest {

	private final ReopenGuard guard = new ReopenGuard();

	@Test
	void theMenuMayOpenWhenNothingWasClosedWithTheKey() {
		assertThat(guard.mayOpen(true)).isTrue();
		assertThat(guard.mayOpen(false)).isTrue();
	}

	@Test
	void holdingTheKeyThatClosedTheMenuDoesNotOpenItAgain() {
		guard.closedByKey();

		assertThat(guard.mayOpen(true)).isFalse();
		assertThat(guard.mayOpen(true)).isFalse();
	}

	/** Repeats that arrived just before the release are still waiting to be read on the tick that sees it. */
	@Test
	void theTickThatSeesTheReleaseStillIgnoresTheKey() {
		guard.closedByKey();
		guard.mayOpen(true);

		assertThat(guard.mayOpen(false)).isFalse();
	}

	@Test
	void theMenuMayOpenAgainFromTheTickAfterTheRelease() {
		guard.closedByKey();
		guard.mayOpen(true);
		guard.mayOpen(false);

		assertThat(guard.mayOpen(true)).isTrue();
	}
}
