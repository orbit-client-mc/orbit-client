package me.hazch.pvpclient.performance.clouds;

/**
 * The vertices of vanilla 1.8.9 fancy clouds ({@code WorldRenderer#renderFancyClouds}), in the same order, with
 * the same texture coordinates, colours and normals. Vanilla adds the sub-cell scroll offset and the camera's
 * height relative to the cloud layer to every vertex; here they are a separate offset, so geometry built with
 * a zero offset can be cached and moved with one translation instead.
 */
public final class CloudGeometry {

	@FunctionalInterface
	public interface Sink {
		void vertex(float x, float y, float z, float u, float v, float red, float green, float blue, float nx, float ny, float nz);
	}

	private static final float TEXEL = 0.00390625F;
	private static final float INSET = 9.765625E-4F;
	private static final int CELL = 8;
	private static final float HEIGHT = 4.0F;
	private static final int FIRST_CELL = -3;
	private static final int LAST_CELL = 4;

	private CloudGeometry() {
	}

	/**
	 * @param texU     vanilla's {@code floor(e) * 0.00390625F}
	 * @param texV     vanilla's {@code floor(i) * 0.00390625F}
	 * @param bottom   vanilla's {@code j > -5.0F}: the camera is low enough to see the undersides
	 * @param top      vanilla's {@code j <= 5.0F}: the camera is high enough to see the tops
	 * @param red      cloud colour (after the anaglyph adjustment)
	 * @param offsetX  vanilla's {@code -ab}
	 * @param offsetY  vanilla's {@code j}
	 * @param offsetZ  vanilla's {@code -ac}
	 */
	public static void emit(Sink out, float texU, float texV, boolean bottom, boolean top, float red, float green, float blue,
			float offsetX, float offsetY, float offsetZ) {
		float sideXRed = red * 0.9F;
		float sideXGreen = green * 0.9F;
		float sideXBlue = blue * 0.9F;
		float bottomRed = red * 0.7F;
		float bottomGreen = green * 0.7F;
		float bottomBlue = blue * 0.7F;
		float sideZRed = red * 0.8F;
		float sideZGreen = green * 0.8F;
		float sideZBlue = blue * 0.8F;
		float y0 = offsetY;
		float y4 = offsetY + HEIGHT;

		for (int cellX = FIRST_CELL; cellX <= LAST_CELL; cellX++) {
			for (int cellZ = FIRST_CELL; cellZ <= LAST_CELL; cellZ++) {
				float aj = cellX * CELL;
				float ak = cellZ * CELL;
				float al = aj + offsetX;
				float am = ak + offsetZ;
				if (bottom) {
					out.vertex(al, y0, am + 8.0F, aj * TEXEL + texU, (ak + 8.0F) * TEXEL + texV, bottomRed, bottomGreen, bottomBlue, 0.0F, -1.0F, 0.0F);
					out.vertex(al + 8.0F, y0, am + 8.0F, (aj + 8.0F) * TEXEL + texU, (ak + 8.0F) * TEXEL + texV, bottomRed, bottomGreen, bottomBlue, 0.0F, -1.0F, 0.0F);
					out.vertex(al + 8.0F, y0, am, (aj + 8.0F) * TEXEL + texU, ak * TEXEL + texV, bottomRed, bottomGreen, bottomBlue, 0.0F, -1.0F, 0.0F);
					out.vertex(al, y0, am, aj * TEXEL + texU, ak * TEXEL + texV, bottomRed, bottomGreen, bottomBlue, 0.0F, -1.0F, 0.0F);
				}
				if (top) {
					float yTop = y4 - INSET;
					out.vertex(al, yTop, am + 8.0F, aj * TEXEL + texU, (ak + 8.0F) * TEXEL + texV, red, green, blue, 0.0F, 1.0F, 0.0F);
					out.vertex(al + 8.0F, yTop, am + 8.0F, (aj + 8.0F) * TEXEL + texU, (ak + 8.0F) * TEXEL + texV, red, green, blue, 0.0F, 1.0F, 0.0F);
					out.vertex(al + 8.0F, yTop, am, (aj + 8.0F) * TEXEL + texU, ak * TEXEL + texV, red, green, blue, 0.0F, 1.0F, 0.0F);
					out.vertex(al, yTop, am, aj * TEXEL + texU, ak * TEXEL + texV, red, green, blue, 0.0F, 1.0F, 0.0F);
				}
				if (cellX > -1) {
					for (int an = 0; an < CELL; an++) {
						float x = al + an;
						float u = (aj + an + 0.5F) * TEXEL + texU;
						out.vertex(x, y0, am + 8.0F, u, (ak + 8.0F) * TEXEL + texV, sideXRed, sideXGreen, sideXBlue, -1.0F, 0.0F, 0.0F);
						out.vertex(x, y4, am + 8.0F, u, (ak + 8.0F) * TEXEL + texV, sideXRed, sideXGreen, sideXBlue, -1.0F, 0.0F, 0.0F);
						out.vertex(x, y4, am, u, ak * TEXEL + texV, sideXRed, sideXGreen, sideXBlue, -1.0F, 0.0F, 0.0F);
						out.vertex(x, y0, am, u, ak * TEXEL + texV, sideXRed, sideXGreen, sideXBlue, -1.0F, 0.0F, 0.0F);
					}
				}
				if (cellX <= 1) {
					for (int an = 0; an < CELL; an++) {
						float x = al + an + 1.0F - INSET;
						float u = (aj + an + 0.5F) * TEXEL + texU;
						out.vertex(x, y0, am + 8.0F, u, (ak + 8.0F) * TEXEL + texV, sideXRed, sideXGreen, sideXBlue, 1.0F, 0.0F, 0.0F);
						out.vertex(x, y4, am + 8.0F, u, (ak + 8.0F) * TEXEL + texV, sideXRed, sideXGreen, sideXBlue, 1.0F, 0.0F, 0.0F);
						out.vertex(x, y4, am, u, ak * TEXEL + texV, sideXRed, sideXGreen, sideXBlue, 1.0F, 0.0F, 0.0F);
						out.vertex(x, y0, am, u, ak * TEXEL + texV, sideXRed, sideXGreen, sideXBlue, 1.0F, 0.0F, 0.0F);
					}
				}
				if (cellZ > -1) {
					for (int an = 0; an < CELL; an++) {
						float z = am + an;
						float v = (ak + an + 0.5F) * TEXEL + texV;
						out.vertex(al, y4, z, aj * TEXEL + texU, v, sideZRed, sideZGreen, sideZBlue, 0.0F, 0.0F, -1.0F);
						out.vertex(al + 8.0F, y4, z, (aj + 8.0F) * TEXEL + texU, v, sideZRed, sideZGreen, sideZBlue, 0.0F, 0.0F, -1.0F);
						out.vertex(al + 8.0F, y0, z, (aj + 8.0F) * TEXEL + texU, v, sideZRed, sideZGreen, sideZBlue, 0.0F, 0.0F, -1.0F);
						out.vertex(al, y0, z, aj * TEXEL + texU, v, sideZRed, sideZGreen, sideZBlue, 0.0F, 0.0F, -1.0F);
					}
				}
				if (cellZ <= 1) {
					for (int an = 0; an < CELL; an++) {
						float z = am + an + 1.0F - INSET;
						float v = (ak + an + 0.5F) * TEXEL + texV;
						out.vertex(al, y4, z, aj * TEXEL + texU, v, sideZRed, sideZGreen, sideZBlue, 0.0F, 0.0F, 1.0F);
						out.vertex(al + 8.0F, y4, z, (aj + 8.0F) * TEXEL + texU, v, sideZRed, sideZGreen, sideZBlue, 0.0F, 0.0F, 1.0F);
						out.vertex(al + 8.0F, y0, z, (aj + 8.0F) * TEXEL + texU, v, sideZRed, sideZGreen, sideZBlue, 0.0F, 0.0F, 1.0F);
						out.vertex(al, y0, z, aj * TEXEL + texU, v, sideZRed, sideZGreen, sideZBlue, 0.0F, 0.0F, 1.0F);
					}
				}
			}
		}
	}
}
