package me.hazch.pvpclient.performance.culling;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CullQueryTest {

	@Test
	void aFreshQueryMatchesNothingButTheOrigin() {
		CullQuery query = new CullQuery();
		assertThat(query.matches(1, 2, 3, 0, 0, 0, 1, 1, 1)).isFalse();
	}

	@Test
	void theSameEyeAndBoxMatch() {
		CullQuery query = new CullQuery();
		query.set(10.5, 64.62, -3.25, 0, 63, 0, 0.6, 64.8, 0.6);
		assertThat(query.matches(10.5, 64.62, -3.25, 0, 63, 0, 0.6, 64.8, 0.6)).isTrue();
	}

	@Test
	void anyMovementOfTheEyeOrTheBoxIsADifferentQuery() {
		CullQuery query = new CullQuery();
		query.set(10.5, 64.62, -3.25, 0, 63, 0, 0.6, 64.8, 0.6);
		assertThat(query.matches(10.500001, 64.62, -3.25, 0, 63, 0, 0.6, 64.8, 0.6)).isFalse();
		assertThat(query.matches(10.5, 64.62, -3.25, 0, 63, 0, 0.6, 64.8, 0.61)).isFalse();
		assertThat(query.matches(10.5, 64.62, -3.25, 0, 63.01, 0, 0.6, 64.8, 0.6)).isFalse();
	}
}
