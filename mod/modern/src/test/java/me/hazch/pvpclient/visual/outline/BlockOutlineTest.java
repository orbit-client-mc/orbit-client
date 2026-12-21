package me.hazch.pvpclient.visual.outline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BlockOutlineTest {

	@Test
	void twoPixelsIsTheGamesOwnWidth() {
		assertThat(BlockOutline.lineWidth(2, 2.5F)).isEqualTo(2.5F);
	}

	@Test
	void widthGrowsWithTheSettingAndTheWindow() {
		assertThat(BlockOutline.lineWidth(8, 2.5F)).isEqualTo(10.0F);
		assertThat(BlockOutline.lineWidth(2, 5.0F)).isEqualTo(5.0F);
	}
}
