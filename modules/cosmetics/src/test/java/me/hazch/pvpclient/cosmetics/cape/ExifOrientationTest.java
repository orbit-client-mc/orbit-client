package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ExifOrientationTest {

	/*
	 * The stored picture, 3 wide and 2 tall:   1 2 3
	 *                                          4 5 6
	 * Each case is how a viewer that follows the tag shows it, row by row.
	 */
	@ParameterizedTest
	@CsvSource({
		"1, 123/456",
		"2, 321/654",
		"3, 654/321",
		"4, 456/123",
		"5, 14/25/36",
		"6, 41/52/63",
		"7, 63/52/41",
		"8, 36/25/14",
	})
	void turnsAPictureTheWayItsTagSays(int orientation, String shown) {
		BufferedImage stored = new BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < 6; i++) {
			stored.setRGB(i % 3, i / 3, 0xFF000000 | i + 1);
		}

		BufferedImage result = ExifOrientation.apply(stored, orientation);

		StringBuilder rows = new StringBuilder();
		for (int y = 0; y < result.getHeight(); y++) {
			rows.append(y == 0 ? "" : "/");
			for (int x = 0; x < result.getWidth(); x++) {
				rows.append(result.getRGB(x, y) & 0xFF);
			}
		}
		assertThat(rows).hasToString(shown);
	}

	@Test
	void readsTheTagWrittenEitherWayRound() {
		assertThat(ExifOrientation.parse(TestImages.exif(ByteOrder.BIG_ENDIAN, 6))).isEqualTo(6);
		assertThat(ExifOrientation.parse(TestImages.exif(ByteOrder.LITTLE_ENDIAN, 8))).isEqualTo(8);
	}

	@Test
	void anythingElseMeansTheRightWayUp() {
		byte[] whole = TestImages.exif(ByteOrder.BIG_ENDIAN, 6);

		assertThat(ExifOrientation.parse("http://ns.adobe.com/xap/1.0/".getBytes(StandardCharsets.US_ASCII)))
			.isEqualTo(1);
		assertThat(ExifOrientation.parse(TestImages.exif(ByteOrder.BIG_ENDIAN, 9))).isEqualTo(1);
		for (int length = 0; length < whole.length - 6; length++) {
			assertThat(ExifOrientation.parse(Arrays.copyOf(whole, length))).as("cut to %d", length).isEqualTo(1);
		}
	}

	@Test
	void aDirectoryPlacedOutsideTheDataIsIgnored() {
		byte[] data = TestImages.exif(ByteOrder.BIG_ENDIAN, 6);
		// The offset of the first directory: far past the end, then negative.
		ByteBuffer.wrap(data).putInt(10, Integer.MAX_VALUE);
		assertThat(ExifOrientation.parse(data)).isEqualTo(1);
		ByteBuffer.wrap(data).putInt(10, -1);
		assertThat(ExifOrientation.parse(data)).isEqualTo(1);
	}
}
