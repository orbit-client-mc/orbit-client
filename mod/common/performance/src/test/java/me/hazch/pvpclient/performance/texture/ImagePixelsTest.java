package me.hazch.pvpclient.performance.texture;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Transparency;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.IndexColorModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImagePixelsTest {

	private static final int W = 37;
	private static final int H = 23;

	private static BufferedImage filled(BufferedImage image, long seed) {
		Random random = new Random(seed);
		WritableRaster raster = image.getRaster();
		int bands = raster.getNumBands();
		int[] max = new int[bands];
		for (int b = 0; b < bands; b++) {
			max[b] = (1 << raster.getSampleModel().getSampleSize(b));
		}
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				for (int b = 0; b < bands; b++) {
					raster.setSample(x, y, b, random.nextInt(max[b]));
				}
			}
		}
		return image;
	}

	/** Same pixels as the JDK, for the whole image and for a region written at an offset with a wider scan. */
	private static void assertSameAsJdk(BufferedImage image) {
		int w = image.getWidth();
		int h = image.getHeight();
		assertThat(ImagePixels.getRGB(image, 0, 0, w, h, null, 0, w)).containsExactly(image.getRGB(0, 0, w, h, null, 0, w));
		int[] ours = new int[200 + 9 * 20];
		int[] jdk = new int[ours.length];
		ImagePixels.getRGB(image, 5, 3, 11, 9, ours, 7, 20);
		image.getRGB(5, 3, 11, 9, jdk, 7, 20);
		assertThat(ours).containsExactly(jdk);
	}

	@Test
	void byteComponentImagesMatchTheJdk() {
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_4BYTE_ABGR), 1));
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_3BYTE_BGR), 2));
	}

	@Test
	void packedIntImagesMatchTheJdk() {
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB), 3));
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB), 4));
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_INT_BGR), 5));
	}

	@Test
	void paletteImagesMatchTheJdk() {
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_BYTE_INDEXED), 6));
		byte[] r = {0, (byte) 255, 10, 20};
		byte[] g = {0, 50, (byte) 200, 30};
		byte[] b = {0, 60, 70, (byte) 250};
		byte[] a = {0, (byte) 128, (byte) 255, 1};
		IndexColorModel twoBits = new IndexColorModel(2, 4, r, g, b, a);
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_BYTE_BINARY, twoBits), 7));
	}

	@Test
	void rgbaInterleavedCustomImagesMatchTheJdk() {
		ComponentColorModel model = new ComponentColorModel(ColorSpace.getInstance(ColorSpace.CS_sRGB), true, false,
			Transparency.TRANSLUCENT, DataBuffer.TYPE_BYTE);
		WritableRaster raster = Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, W, H, W * 4, 4, new int[] {0, 1, 2, 3}, null);
		assertSameAsJdk(filled(new BufferedImage(model, raster, false, null), 8));
	}

	@Test
	void subimagesMatchTheJdk() {
		BufferedImage big = filled(new BufferedImage(W + 10, H + 10, BufferedImage.TYPE_4BYTE_ABGR), 9);
		assertSameAsJdk(big.getSubimage(4, 6, W, H));
		BufferedImage packed = filled(new BufferedImage(W + 10, H + 10, BufferedImage.TYPE_INT_ARGB), 10);
		assertSameAsJdk(packed.getSubimage(3, 2, W, H));
	}

	@Test
	void otherImagesGoThroughTheJdk() {
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_BYTE_GRAY), 11));
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE), 12));
		assertSameAsJdk(filled(new BufferedImage(W, H, BufferedImage.TYPE_USHORT_GRAY), 13));
	}

	@Test
	void decodedPngsMatchTheJdk() throws IOException {
		for (int type : new int[] {BufferedImage.TYPE_4BYTE_ABGR, BufferedImage.TYPE_3BYTE_BGR, BufferedImage.TYPE_BYTE_INDEXED,
			BufferedImage.TYPE_BYTE_GRAY}) {
			ByteArrayOutputStream png = new ByteArrayOutputStream();
			ImageIO.write(filled(new BufferedImage(W, H, type), type), "png", png);
			assertSameAsJdk(ImageIO.read(new ByteArrayInputStream(png.toByteArray())));
		}
	}

	@Test
	void emptyRegionsReturnTheGivenArray() {
		int[] out = new int[4];
		assertThat(ImagePixels.getRGB(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), 0, 0, 0, 0, out, 0, 0)).isSameAs(out);
	}
}
