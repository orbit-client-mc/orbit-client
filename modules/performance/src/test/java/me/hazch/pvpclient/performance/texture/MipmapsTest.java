package me.hazch.pvpclient.performance.texture;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import org.junit.jupiter.api.Test;

class MipmapsTest {

	/** Vanilla 1.8.9 {@code TextureUtil.generateMipmaps} and its blend helpers, verbatim apart from names. */
	private static final class Vanilla {

		private static final int[] BUFFER = new int[4];

		static int[][] generateMipmaps(int mipmaps, int width, int[][] pixels) {
			int[][] is = new int[mipmaps + 1][];
			is[0] = pixels[0];
			if (mipmaps > 0) {
				boolean bl = false;
				for (int i = 0; i < pixels.length; i++) {
					if (pixels[0][i] >> 24 == 0) {
						bl = true;
						break;
					}
				}
				for (int i = 1; i <= mipmaps; i++) {
					if (pixels[i] != null) {
						is[i] = pixels[i];
					} else {
						int[] js = is[i - 1];
						int[] ks = new int[js.length >> 2];
						int j = width >> i;
						int k = ks.length / j;
						int l = j << 1;
						for (int m = 0; m < j; m++) {
							for (int n = 0; n < k; n++) {
								int o = 2 * (m + n * l);
								ks[m + n * j] = blendPixels(js[o], js[o + 1], js[o + l], js[o + 1 + l], bl);
							}
						}
						is[i] = ks;
					}
				}
			}
			return is;
		}

		static int blendPixels(int tl, int tr, int bl, int br, boolean transparent) {
			if (!transparent) {
				int i = components(tl, tr, bl, br, 24);
				int j = components(tl, tr, bl, br, 16);
				int k = components(tl, tr, bl, br, 8);
				int l = components(tl, tr, bl, br, 0);
				return i << 24 | j << 16 | k << 8 | l;
			}
			BUFFER[0] = tl;
			BUFFER[1] = tr;
			BUFFER[2] = bl;
			BUFFER[3] = br;
			float f = 0.0F;
			float g = 0.0F;
			float h = 0.0F;
			float m = 0.0F;
			for (int n = 0; n < 4; n++) {
				if (BUFFER[n] >> 24 != 0) {
					f += (float) Math.pow((BUFFER[n] >> 24 & 0xFF) / 255.0F, 2.2);
					g += (float) Math.pow((BUFFER[n] >> 16 & 0xFF) / 255.0F, 2.2);
					h += (float) Math.pow((BUFFER[n] >> 8 & 0xFF) / 255.0F, 2.2);
					m += (float) Math.pow((BUFFER[n] >> 0 & 0xFF) / 255.0F, 2.2);
				}
			}
			f /= 4.0F;
			g /= 4.0F;
			h /= 4.0F;
			m /= 4.0F;
			int n = (int) (Math.pow(f, 0.45454545454545453) * 255.0);
			int o = (int) (Math.pow(g, 0.45454545454545453) * 255.0);
			int p = (int) (Math.pow(h, 0.45454545454545453) * 255.0);
			int q = (int) (Math.pow(m, 0.45454545454545453) * 255.0);
			if (n < 96) {
				n = 0;
			}
			return n << 24 | o << 16 | p << 8 | q;
		}

		static int components(int tl, int tr, int bl, int br, int shift) {
			float f = (float) Math.pow((tl >> shift & 0xFF) / 255.0F, 2.2);
			float g = (float) Math.pow((tr >> shift & 0xFF) / 255.0F, 2.2);
			float h = (float) Math.pow((bl >> shift & 0xFF) / 255.0F, 2.2);
			float i = (float) Math.pow((br >> shift & 0xFF) / 255.0F, 2.2);
			float j = (float) Math.pow((f + g + h + i) * 0.25, 0.45454545454545453);
			return (int) (j * 255.0);
		}
	}

	private static int randomPixel(Random random, boolean holes) {
		int pixel = random.nextInt();
		if (holes && random.nextInt(4) == 0) {
			return pixel & 0x00FFFFFF;
		}
		// Few distinct values per channel make equal and near-equal samples, where rounding matters most.
		return random.nextBoolean() ? pixel : (pixel & 0x0F0F0F0F) * 17 | 0xFF000000;
	}

	@Test
	void pixelBlendsMatchVanillaWithAndWithoutHoles() {
		Random random = new Random(42);
		for (int i = 0; i < 2_000_000; i++) {
			boolean holes = (i & 1) == 0;
			int a = randomPixel(random, holes);
			int b = randomPixel(random, holes);
			int c = randomPixel(random, holes);
			int d = randomPixel(random, holes);
			assertThat(Mipmaps.blend(a, b, c, d, holes)).as("%08x %08x %08x %08x holes=%s", a, b, c, d, holes)
				.isEqualTo(Vanilla.blendPixels(a, b, c, d, holes));
		}
	}

	@Test
	void blendsOfEqualPixelsMatchVanilla() {
		for (int value = 0; value < 256; value++) {
			int pixel = 0xFF000000 | value * 0x010101;
			assertThat(Mipmaps.blend(pixel, pixel, pixel, pixel, false)).isEqualTo(Vanilla.blendPixels(pixel, pixel, pixel, pixel,
				false));
			int faded = value << 24 | value * 0x010101;
			assertThat(Mipmaps.blend(faded, faded, faded, 0, true)).isEqualTo(Vanilla.blendPixels(faded, faded, faded, 0, true));
		}
	}

	@Test
	void stepsAreExactAtEveryBoundary() {
		float[] sums = Mipmaps.steps(Mipmaps::vanillaFromSum, 4.0F);
		float[] averages = Mipmaps.steps(Mipmaps::vanillaFromAverage, 1.0F);
		for (int out = 1; out < 256; out++) {
			assertThat(Mipmaps.vanillaFromSum(sums[out])).isEqualTo(out);
			assertThat(Mipmaps.vanillaFromSum(Math.nextDown(sums[out]))).isEqualTo(out - 1);
			assertThat(Mipmaps.vanillaFromAverage(averages[out])).isEqualTo(out);
			assertThat(Mipmaps.vanillaFromAverage(Math.nextDown(averages[out]))).isEqualTo(out - 1);
		}
	}

	@Test
	void wholeMipmapChainsMatchVanilla() {
		Random random = new Random(7);
		for (int[] size : new int[][] {{16, 16}, {256, 256}, {32, 128}, {64, 16}}) {
			for (boolean holes : new boolean[] {false, true}) {
				int[] base = new int[size[0] * size[1]];
				for (int i = 0; i < base.length; i++) {
					base[i] = randomPixel(random, holes);
				}
				if (holes) {
					base[0] &= 0x00FFFFFF;
				} else {
					base[0] |= 0xFF000000;
				}
				int levels = 4;
				int[][] input = new int[levels + 1][];
				input[0] = base;
				int[][] copy = new int[levels + 1][];
				copy[0] = base;
				assertThat(Mipmaps.generate(levels, size[0], input)).isDeepEqualTo(Vanilla.generateMipmaps(levels, size[0], copy));
			}
		}
	}

	@Test
	void givenLevelsAreKeptAndZeroLevelsReturnsTheBase() {
		int[] base = new int[16 * 16];
		int[] given = new int[8 * 8];
		int[][] input = {base, given, null};
		int[][] result = Mipmaps.generate(2, 16, input);
		assertThat(result[0]).isSameAs(base);
		assertThat(result[1]).isSameAs(given);
		assertThat(result[2]).hasSize(16);
		int[][] unchanged = Mipmaps.generate(0, 16, new int[][] {base});
		assertThat(unchanged).hasDimensions(1, base.length);
		assertThat(unchanged[0]).isSameAs(base);
	}
}
