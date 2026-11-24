package me.hazch.pvpclient.security.guard;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SessionLogRedactorTest {

	@Test
	void removesAccessTokenFromSessionLine() {
		String line = "(Session ID is token:eyJhbGciOi.secret-part:0123456789abcdef0123456789abcdef)";

		String redacted = SessionLogRedactor.redact(line);

		assertThat(redacted).doesNotContain("eyJhbGciOi").doesNotContain("secret-part");
		assertThat(redacted).isEqualTo("(Session ID is <redacted>)");
	}

	@Test
	void leavesUnrelatedMessagesUntouched() {
		assertThat(SessionLogRedactor.redact("Setting user: enzotest123")).isEqualTo("Setting user: enzotest123");
	}

	@Test
	void redactsOfflineSessionIdsToo() {
		assertThat(SessionLogRedactor.redact("(Session ID is -)")).isEqualTo("(Session ID is <redacted>)");
	}

	@Test
	void toleratesNull() {
		assertThat(SessionLogRedactor.redact(null)).isNull();
	}
}
