package me.hazch.pvpclient.shader.shadow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import me.hazch.pvpclient.shader.program.PackConstants;
import org.junit.jupiter.api.Test;

class ShadowSettingsTest {

	private static PackConstants constants(String body) {
		return PackConstants.parse(List.of(body));
	}

	@Test
	void aPackThatSaysNothingGetsTheDefaults() {
		ShadowSettings settings = ShadowSettings.of(PackConstants.defaults());

		assertThat(settings.resolution()).isEqualTo(PackConstants.DEFAULT_SHADOW_MAP_RESOLUTION);
		assertThat(settings.distance()).isEqualTo(PackConstants.DEFAULT_SHADOW_DISTANCE);
	}

	@Test
	void theResolutionAThePackAsksForIsUsedUpToTheLimit() {
		assertThat(ShadowSettings.of(constants("const int shadowMapResolution = 2048;")).resolution()).isEqualTo(2048);
		assertThat(ShadowSettings.of(constants("const int shadowMapResolution = 8192;")).resolution()).isEqualTo(ShadowSettings.MAX_RESOLUTION);
	}

	@Test
	void aNonsensicalResolutionIsBroughtInsideTheLimits() {
		assertThat(ShadowSettings.of(constants("const int shadowMapResolution = 4;")).resolution()).isEqualTo(ShadowSettings.MIN_RESOLUTION);
		assertThat(ShadowSettings.of(constants("const int shadowMapResolution = -300;")).resolution()).isEqualTo(ShadowSettings.MIN_RESOLUTION);
	}

	@Test
	void aNonsensicalDistanceFallsBackToTheDefault() {
		assertThat(ShadowSettings.of(constants("const float shadowDistance = 0.0;")).distance()).isEqualTo(PackConstants.DEFAULT_SHADOW_DISTANCE);
		assertThat(ShadowSettings.of(constants("const float shadowDistance = -10.0;")).distance()).isEqualTo(PackConstants.DEFAULT_SHADOW_DISTANCE);
		assertThat(ShadowSettings.of(constants("const float shadowDistance = 192.0;")).distance()).isEqualTo(192.0F);
	}

	@Test
	void theRecordRefusesValuesOutsideItsLimits() {
		assertThatThrownBy(() -> new ShadowSettings(64, 128.0F, 2.0F)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ShadowSettings(1024, 0.0F, 2.0F)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void aDistanceOrAGridBeyondTheLimitIsBroughtBackAndOneThatIsNotANumberIsIgnored() {
		assertThat(ShadowSettings.of(constants("const float shadowDistance = 100000.0;")).distance()).isEqualTo(ShadowSettings.MAX_DISTANCE);
		assertThat(ShadowSettings.of(constants("const float shadowDistance = 1e999;")).distance()).isEqualTo(PackConstants.DEFAULT_SHADOW_DISTANCE);
		assertThat(ShadowSettings.of(constants("const float shadowIntervalSize = 9000.0;")).interval()).isEqualTo(ShadowSettings.MAX_INTERVAL);
		assertThat(ShadowSettings.of(constants("const float shadowIntervalSize = -3.0;")).interval()).isZero();
		assertThat(ShadowSettings.of(constants("const float shadowIntervalSize = 1e999;")).interval()).isEqualTo(ShadowMatrices.DEFAULT_INTERVAL);
		assertThat(constants("const float sunPathRotation = 1e999;").sunPathRotation()).isEqualTo(PackConstants.DEFAULT_SUN_PATH_ROTATION);
	}
}
