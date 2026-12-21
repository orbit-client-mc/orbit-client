package me.hazch.pvpclient.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LaunchSessionTest {

	@Test
	void takesAMinecraftServicesTokenAsAnAccount() {
		assertThat(LaunchSession.hasAccount("eyJraWQiOiIx.eyJ4dWlkIjoiMiJ9.c2lnbmF0dXJl")).isTrue();
	}

	@Test
	void takesTheStandInsOfAStartWithoutAnAccountAsNone() {
		for (String token : new String[] {null, "", "0", "FabricMC", "-", "eyJ", "eyJ.only-two", "a.b.c"}) {
			assertThat(LaunchSession.hasAccount(token)).as(String.valueOf(token)).isFalse();
		}
	}
}
