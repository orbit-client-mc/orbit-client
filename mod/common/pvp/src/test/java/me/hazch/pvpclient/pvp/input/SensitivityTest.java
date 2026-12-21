package me.hazch.pvpclient.pvp.input;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class SensitivityTest {

	@Test
	void hundredPercentIsTheVanillaDefault() {
		assertThat(Sensitivity.optionValue(100)).isEqualTo(0.5F);
	}

	@Test
	void percentMatchesWhatTheVanillaSliderShows() {
		assertThat(Sensitivity.optionValue(200)).isEqualTo(1.0F);
		assertThat(Sensitivity.optionValue(87)).isCloseTo(0.435F, within(1.0E-6F));
	}

	@Test
	void verticalSensitivityScalesOnlyThePitch() {
		assertThat(Sensitivity.vertical(10.0F, 100)).isEqualTo(10.0F);
		assertThat(Sensitivity.vertical(10.0F, 50)).isEqualTo(5.0F);
		assertThat(Sensitivity.vertical(-4.0F, 150)).isEqualTo(-6.0F);
	}

	@Test
	void verticalSensitivityScalesADoublePitchTheSameWay() {
		assertThat(Sensitivity.vertical(10.0, 100)).isEqualTo(10.0);
		assertThat(Sensitivity.vertical(10.0, 50)).isEqualTo(5.0);
		assertThat(Sensitivity.vertical(-4.0, 150)).isEqualTo(-6.0);
	}
}
