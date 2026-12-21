package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CapeMipmapsTest {

	@Test
	void aPictureHasALevelForEveryHalvingOfItsLongestSide() {
		assertThat(CapeMipmaps.levels(1, 1)).isEqualTo(1);
		assertThat(CapeMipmaps.levels(640, 1024)).isEqualTo(11);
		assertThat(CapeMipmaps.levels(320, 511)).isEqualTo(9);
	}

	@Test
	void aSideHalvesPerLevelButNeverDropsBelowOnePixel() {
		assertThat(CapeMipmaps.side(640, 1)).isEqualTo(320);
		assertThat(CapeMipmaps.side(5, 1)).isEqualTo(2);
		assertThat(CapeMipmaps.side(640, 10)).isEqualTo(1);
	}

	@Test
	void eachPixelOfTheNextLevelAveragesTheBlockItCovers() {
		int[] picture = {
			0xFF000000, 0xFFFFFFFF, 0xFF102030, 0xFF102030,
			0xFFFFFFFF, 0xFF000000, 0xFF102030, 0xFF102030};

		int[] half = CapeMipmaps.half(picture, 4, 2);

		assertThat(half).containsExactly(0xFF808080, 0xFF102030);
	}

	@Test
	void anOddSideDropsItsLastRowAndColumn() {
		int[] picture = {
			0xFF0000FF, 0xFF0000FF, 0xFFFF0000,
			0xFF0000FF, 0xFF0000FF, 0xFFFF0000,
			0xFFFF0000, 0xFFFF0000, 0xFFFF0000};

		int[] half = CapeMipmaps.half(picture, 3, 3);

		assertThat(half).containsExactly(0xFF0000FF);
	}

	@Test
	void aSinglePixelStaysAsItIs() {
		assertThat(CapeMipmaps.half(new int[] {0x80123456}, 1, 1)).containsExactly(0x80123456);
	}

	@Test
	void seeThroughnessIsAveragedLikeTheColours() {
		int[] picture = {0x00FFFFFF, 0xFFFFFFFF, 0x00FFFFFF, 0xFFFFFFFF};

		assertThat(CapeMipmaps.half(picture, 2, 2)).containsExactly(0x80FFFFFF);
	}
}
