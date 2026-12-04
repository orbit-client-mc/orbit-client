package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** The numbers a pack declares for the renderer. */
class PackConstantsTest {

	@Test
	void aPackThatSaysNothingGetsOptiFinesDefaults() {
		PackConstants constants = PackConstants.parse(List.of("void main() {}"));

		assertThat(constants.sunPathRotation()).isZero();
		assertThat(constants.shadowDistance()).isEqualTo(128.0F);
		assertThat(constants.eyeBrightnessHalflife()).isEqualTo(10.0F);
		assertThat(constants.centerDepthHalflife()).isEqualTo(1.0F);
		assertThat(constants.wetnessHalflife()).isEqualTo(600.0F);
		assertThat(constants.drynessHalflife()).isEqualTo(200.0F);
		assertThat(constants.shadowMapResolution()).isEqualTo(1024);
		assertThat(constants.noiseTextureResolution()).isEqualTo(256);
		assertThat(constants.shadowIntervalSize()).isEqualTo(2.0F);
	}

	@Test
	void readsWhatSildursDeclaresWithItsCommentsAndSuffixes() {
		PackConstants constants = PackConstants.parse(List.of("""
			const float shadowDistance = 110.0;			//Render distance of shadows. [60.0 70.0]
			const int shadowMapResolution = 3072;		//Shadows resolution.
			const float	sunPathRotation	= -40.0;		//[-10.0 -20.0]
			const float centerDepthHalflife = 2.0f;
			const float wetnessHalflife = 200.0f;
			const int noiseTextureResolution = 128;
			"""));

		assertThat(constants.shadowDistance()).isEqualTo(110.0F);
		assertThat(constants.shadowMapResolution()).isEqualTo(3072);
		assertThat(constants.sunPathRotation()).isEqualTo(-40.0F);
		assertThat(constants.centerDepthHalflife()).isEqualTo(2.0F);
		assertThat(constants.wetnessHalflife()).isEqualTo(200.0F);
		assertThat(constants.noiseTextureResolution()).isEqualTo(128);
	}

	@Test
	void theFirstDeclarationWins() {
		PackConstants constants = PackConstants.parse(List.of("const float shadowDistance = 60.0;\n", "const float shadowDistance = 90.0;\n"));

		assertThat(constants.shadowDistance()).isEqualTo(60.0F);
	}

	@Test
	void ignoresADeclarationThatIsNotANumberOrIsCommentedOut() {
		PackConstants constants = PackConstants.parse(List.of("""
			const float shadowDistance = a * 2.0;
			//const float sunPathRotation = 30.0;
			const float eyeBrightnessHalflife = 12.5;
			"""));

		assertThat(constants.shadowDistance()).isEqualTo(128.0F);
		assertThat(constants.sunPathRotation()).isZero();
		assertThat(constants.eyeBrightnessHalflife()).isEqualTo(12.5F);
	}

	@Test
	void aHostileFileOfDeclarationsIsReadQuickly() {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < 20_000; i++) {
			text.append("const float c").append(i).append(" = 1.0;\n");
		}

		Assertions.assertTimeoutPreemptively(Duration.ofSeconds(5), () -> PackConstants.parse(List.of(text.toString())));
	}

	@Test
	void aHugeNumberOnOneLineIsRefusedQuicklyInsteadOfTakingMinutes() {
		String hostile = "const float x = " + "1".repeat(100_000) + " ";

		long start = System.nanoTime();
		PackConstants constants = PackConstants.parse(List.of(hostile));

		assertThat((System.nanoTime() - start) / 1_000_000L).isLessThan(2_000L);
		assertThat(constants.sunPathRotation()).isEqualTo(PackConstants.DEFAULT_SUN_PATH_ROTATION);
	}
}
