package me.hazch.pvpclient.brand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

class BrandImagesTest {

	@Test
	void turnsArgbPixelsIntoRgbaBytesRowByRow() {
		BufferedImage image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, 0x80112233);
		image.setRGB(1, 0, 0xFF445566);

		ByteBuffer rgba = BrandImages.rgba(image);

		assertThat(rgba.isDirect()).isTrue();
		assertThat(rgba.position()).isZero();
		assertThat(rgba.limit()).isEqualTo(8);
		byte[] bytes = new byte[8];
		rgba.get(bytes);
		assertThat(bytes).containsExactly(0x11, 0x22, 0x33, 0x80, 0x44, 0x55, 0x66, 0xFF);
	}

	@Test
	void shipsASquareWindowIconForEverySize() throws IOException {
		for (int size : WindowIcon.SIZES) {
			BufferedImage icon = BrandImages.read(WindowIcon.path(size));

			assertThat(icon.getWidth()).as("icon %d", size).isEqualTo(size);
			assertThat(icon.getHeight()).as("icon %d", size).isEqualTo(size);
		}
	}

	@Test
	void putsTheBaseWindowIconFirst() {
		// SDL treats the first surface as the 1x icon and the rest as alternates.
		assertThat(WindowIcon.SIZES[0]).isEqualTo(32);
		assertThat(WindowIcon.SIZES).doesNotHaveDuplicates();
	}

	@Test
	void shipsTheLoadingScreenBadgeAtItsDrawScale() throws IOException {
		BufferedImage badge = BrandImages.read(SplashBadge.TEXTURE);

		assertThat(badge.getHeight() / SplashBadge.SCALE).isBetween(12, 24);
		assertThat(badge.getWidth()).isGreaterThan(badge.getHeight());
	}

	@Test
	void titleBadgeFitsBetweenTheLogoAndTheButtonsOnTheSmallestTitleScreen() throws IOException {
		BufferedImage badge = BrandImages.read(TitleBadge.TEXTURE);
		// 854x480 at GUI scale 2: logo ends at y 74, buttons start at 240 / 4 + 48 = 108.
		int room = 108 - 74;

		assertThat(badge.getHeight() / SplashBadge.SCALE).isLessThan(room - 4);
		assertThat(badge.getWidth()).isGreaterThan(badge.getHeight());
	}

	@Test
	void reportsAMissingImageByItsPath() {
		assertThatThrownBy(() -> BrandImages.read("/assets/pvpclient-brand/missing.png"))
			.isInstanceOf(IOException.class)
			.hasMessageContaining("missing.png");
	}
}
