package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CapeFitTest {

	@Test
	void cropsTheCentreOfAWideImageToTheShapeOfACape() {
		CapeFit fit = CapeFit.of(1600, 800, 1);

		assertThat(fit.cropWidth()).isEqualTo(500);
		assertThat(fit.cropHeight()).isEqualTo(800);
		assertThat(fit.cropX()).isEqualTo(550);
		assertThat(fit.cropY()).isZero();
	}

	@Test
	void cropsTheCentreOfATallImage() {
		CapeFit fit = CapeFit.of(500, 2000, 1);

		assertThat(fit.cropWidth()).isEqualTo(500);
		assertThat(fit.cropHeight()).isEqualTo(800);
		assertThat(fit.cropY()).isEqualTo(600);
	}

	@Test
	void aBigPictureIsReducedToTheLargestFace() {
		CapeFit fit = CapeFit.of(4000, 3000, 1);

		assertThat(fit.width()).isEqualTo(640);
		assertThat(fit.height()).isEqualTo(1024);
	}

	@Test
	void aSmallImageIsNotEnlarged() {
		CapeFit fit = CapeFit.of(10, 16, 1);

		assertThat(fit.width()).isEqualTo(10);
		assertThat(fit.height()).isEqualTo(16);
	}

	@Test
	void anAnimationUsesSmallerFaces() {
		CapeFit fit = CapeFit.of(1000, 1600, 20);

		assertThat(fit.width()).isEqualTo(320);
		assertThat(fit.height()).isEqualTo(512);
	}

	@Test
	void manyFramesShrinkSoThatAllOfThemFitInTheMemoryAllowed() {
		for (int frames : new int[] {2, 45, 60, 120, CapeFit.MAX_FRAMES}) {
			CapeFit fit = CapeFit.of(2000, 2000, frames);

			assertThat((long) fit.width() * fit.height() * frames).isLessThanOrEqualTo(CapeFit.ANIMATION_PIXELS);
		}
	}

	@Test
	void evenASliverOfAnImageGivesAFaceOfAtLeastOnePixel() {
		CapeFit fit = CapeFit.of(1, 5000, 1);

		assertThat(fit.cropWidth()).isEqualTo(1);
		assertThat(fit.cropHeight()).isEqualTo(1);
		assertThat(fit.width()).isEqualTo(1);
		assertThat(fit.height()).isEqualTo(1);
	}
}
