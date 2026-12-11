package me.hazch.pvpclient.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MsaClientIdTest {

	@Test
	void prefersTheSystemProperty() {
		assertThat(MsaClientId.resolve("from-property", "from-jar")).isEqualTo("from-property");
	}

	@Test
	void usesTheOneInTheJarWithoutAProperty() {
		assertThat(MsaClientId.resolve(null, "from-jar")).isEqualTo("from-jar");
		assertThat(MsaClientId.resolve("  ", " from-jar ")).isEqualTo("from-jar");
	}

	@Test
	void isEmptyWhenNeitherHasOne() {
		assertThat(MsaClientId.resolve(null, null)).isEmpty();
		assertThat(MsaClientId.resolve("", "  ")).isEmpty();
	}

	@Test
	void ignoresAPlaceholderTheBuildDidNotFill() {
		assertThat(MsaClientId.resolve(null, "${msaClientId}")).isEmpty();
	}

	@Test
	void theBuildPutsItsClientIdInTheJar() {
		// The launcher passes no property, so without this the account screen is off in every game it starts.
		assertThat(MsaClientId.bundled()).matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
	}
}
