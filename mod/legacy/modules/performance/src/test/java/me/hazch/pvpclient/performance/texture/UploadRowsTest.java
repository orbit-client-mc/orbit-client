package me.hazch.pvpclient.performance.texture;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UploadRowsTest {

	private static final int BUFFER_PIXELS = 4194304;

	@Test
	void aSkinUploadsInOneSliceOfItsOwnHeight() {
		int vanillaRows = BUFFER_PIXELS / 64;

		int rows = UploadRows.perSlice(vanillaRows, 64);

		assertThat(rows).isEqualTo(64);
		assertThat(rows * 64).isEqualTo(64 * 64);
	}

	@Test
	void imagesTallerThanTheBufferKeepVanillaSlices() {
		int vanillaRows = BUFFER_PIXELS / 8192;

		assertThat(UploadRows.perSlice(vanillaRows, 8192)).isEqualTo(vanillaRows);
	}

	@Test
	void theSlicesCoverTheSameRowsAsVanilla() {
		int width = 300;
		int height = 70;
		int vanillaRows = BUFFER_PIXELS / width;
		int rows = UploadRows.perSlice(vanillaRows, height);

		// Vanilla loop: for (l = 0; l < w * h; l += w * k) { m = l / w; n = min(k, h - m); }
		int covered = 0;
		int slices = 0;
		for (int l = 0; l < width * height; l += width * rows) {
			int m = l / width;
			covered += Math.min(rows, height - m);
			slices++;
		}

		assertThat(covered).isEqualTo(height);
		assertThat(slices).isEqualTo(1);
	}
}
