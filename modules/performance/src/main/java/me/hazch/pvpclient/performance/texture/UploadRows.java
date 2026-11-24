package me.hazch.pvpclient.performance.texture;

/**
 * Rows per upload slice for {@code TextureUtil}'s image upload. Vanilla slices an image into blocks that fit its
 * 4M-pixel upload buffer and allocates a pixel array of that full block size (16 MiB) on every upload, even
 * for a 64x64 skin. G1 treats arrays that large as humongous objects, so each skin loaded on a world change can
 * start an old-generation collection. Capping the block at the image height uploads the same pixels in the same
 * slices with an array no larger than the image.
 */
public final class UploadRows {

	private UploadRows() {
	}

	public static int perSlice(int vanillaRows, int imageHeight) {
		return imageHeight > 0 ? Math.min(vanillaRows, imageHeight) : vanillaRows;
	}
}
