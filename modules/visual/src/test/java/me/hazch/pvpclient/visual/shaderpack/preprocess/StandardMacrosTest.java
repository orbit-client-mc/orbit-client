package me.hazch.pvpclient.visual.shaderpack.preprocess;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StandardMacrosTest {

	@Test
	void minecraftVersionIsTheNumericFormOfTheGameVersion() {
		assertThat(StandardMacros.minecraft("Windows 11")).containsEntry("MC_VERSION", "10809");
	}

	@Test
	void exactlyOneOsMacroIsDefined() {
		assertThat(StandardMacros.minecraft("Windows 11")).containsKey("MC_OS_WINDOWS").doesNotContainKey("MC_OS_LINUX");
		assertThat(StandardMacros.minecraft("Linux")).containsKey("MC_OS_LINUX").doesNotContainKey("MC_OS_WINDOWS");
		assertThat(StandardMacros.minecraft("Mac OS X")).containsKey("MC_OS_MAC");
		assertThat(StandardMacros.minecraft("Darwin")).containsKey("MC_OS_MAC").doesNotContainKey("MC_OS_WINDOWS");
		assertThat(StandardMacros.minecraft("Plan 9")).containsKey("MC_OS_UNKNOWN");
	}
}
