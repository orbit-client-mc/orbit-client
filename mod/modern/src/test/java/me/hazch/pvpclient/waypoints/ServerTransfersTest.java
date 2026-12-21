package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ServerTransfersTest {

	@Test
	void onlyTheConnectionATransferOpenedCounts() {
		Object direct = new Object();
		Object transferred = new Object();

		ServerTransfers.arrived(transferred);

		assertThat(ServerTransfers.isTransferred(transferred)).isTrue();
		assertThat(ServerTransfers.isTransferred(direct)).isFalse();
		assertThat(ServerTransfers.isTransferred(null)).isFalse();
	}

	@Test
	void aLaterTransferReplacesTheEarlierOne() {
		Object first = new Object();
		Object second = new Object();

		ServerTransfers.arrived(first);
		ServerTransfers.arrived(second);

		assertThat(ServerTransfers.isTransferred(first)).isFalse();
		assertThat(ServerTransfers.isTransferred(second)).isTrue();
	}
}
