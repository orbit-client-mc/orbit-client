package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class FontSizeTest {

	@Test
	void givesTheCapitalsTheirHeightAtFullSize() {
		float size = FontSize.emPixels(0.75D, 100);

		assertThat(size * 0.75F).isCloseTo(FontSize.CAP_PIXELS, within(1.0e-4F));
	}

	@Test
	void growsWithThePercentage() {
		assertThat(FontSize.emPixels(0.7D, 115)).isGreaterThan(FontSize.emPixels(0.7D, 100));
		assertThat(FontSize.emPixels(0.7D, 80)).isCloseTo(FontSize.emPixels(0.7D, 100) * 0.8F, within(1.0e-4F));
	}

	@Test
	void refusesAFontWithoutARealCapital() {
		assertThatThrownBy(() -> FontSize.emPixels(0.0D, 100)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> FontSize.emPixels(0.05D, 100)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> FontSize.emPixels(Double.NaN, 100)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> FontSize.emPixels(3.0D, 100)).isInstanceOf(IllegalArgumentException.class);
	}
}
