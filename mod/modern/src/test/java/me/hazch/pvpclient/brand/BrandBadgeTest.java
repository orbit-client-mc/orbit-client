package me.hazch.pvpclient.brand;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BrandBadgeTest {

	private static final float BADGE_HEIGHT = 19.25F;
	/** The title screen's buttons start at a quarter of its height plus 48. */
	private static final int SMALLEST_BUTTONS_TOP = 240 / 4 + 48;

	@Test
	void sitsCentredInTheGap() {
		assertThat(BrandBadge.centredTop(100, 140, 20)).isEqualTo(110);
	}

	@Test
	void isLeftOutWhenTheGapIsTooShort() {
		assertThat(BrandBadge.centredTop(100, 120, 20)).isNaN();
	}

	@Test
	void fitsUnderTheLogoOnTheSmallestTitleScreen() {
		assertThat(BrandBadge.TITLE_LOGO_BOTTOM).isEqualTo(81);
		assertThat(BrandBadge.centredTop(BrandBadge.TITLE_LOGO_BOTTOM, SMALLEST_BUTTONS_TOP, BADGE_HEIGHT)).isNotNaN();
	}
}
