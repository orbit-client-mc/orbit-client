package me.hazch.pvpclient.visual.post;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PostMathScaledTest {

	@Test
	void hundredPercentIsOne() {
		assertThat(PostMath.scaled(100)).isEqualTo(1.0F);
	}

	@Test
	void keepsNegativeValues() {
		assertThat(PostMath.scaled(-50)).isEqualTo(-0.5F);
	}

	@Test
	void keepsValuesAboveOneHundred() {
		assertThat(PostMath.scaled(200)).isEqualTo(2.0F);
	}
}
