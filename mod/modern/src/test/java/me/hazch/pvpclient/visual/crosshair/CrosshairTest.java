package me.hazch.pvpclient.visual.crosshair;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CrosshairTest {

	@Test
	void centresOnTheSamePixelAsTheGamesSprite() {
		int spriteSize = 15;
		for (int guiSize : new int[] {320, 321, 480, 427}) {
			int spriteCentre = (guiSize - spriteSize) / 2 + spriteSize / 2;

			assertThat(Crosshair.centre(guiSize)).as("gui size %d", guiSize).isEqualTo(spriteCentre);
		}
	}
}
