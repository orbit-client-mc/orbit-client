package me.hazch.pvpclient.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BundledClientIdTest {

	@Test
	void theBuildPutsItsClientIdInTheJar() {
		// The launcher passes no property, so without this the account screen is off in every game it starts.
		assertThat(MsaClientId.bundled()).matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
	}
}
