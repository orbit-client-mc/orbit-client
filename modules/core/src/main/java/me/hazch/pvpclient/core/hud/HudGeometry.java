package me.hazch.pvpclient.core.hud;

/**
 * Converts between a {@link HudPlacement} and the element's rectangle on a screen, in GUI pixels. The element is
 * always kept fully on screen.
 */
public final class HudGeometry {

	/** Top-left corner and scaled size. */
	public record Box(float x, float y, float width, float height) {

		public boolean contains(float px, float py) {
			return px >= x && py >= y && px < x + width && py < y + height;
		}
	}

	private HudGeometry() {
	}

	/** Where an element of the given unscaled size is drawn. */
	public static Box resolve(HudPlacement placement, int width, int height, int screenWidth, int screenHeight) {
		float scaledWidth = width * placement.scale();
		float scaledHeight = height * placement.scale();
		HudAnchor anchor = placement.anchor();
		float x = anchor.fractionX() * screenWidth + placement.x() - anchor.fractionX() * scaledWidth;
		float y = anchor.fractionY() * screenHeight + placement.y() - anchor.fractionY() * scaledHeight;
		return new Box(clamp(x, screenWidth - scaledWidth), clamp(y, screenHeight - scaledHeight), scaledWidth, scaledHeight);
	}

	/**
	 * The placement that puts the element's top-left corner at ({@code x}, {@code y}), anchored to the third of
	 * the screen its centre is in.
	 */
	public static HudPlacement moveTo(HudPlacement placement, float x, float y, int width, int height, int screenWidth,
			int screenHeight) {
		float scaledWidth = width * placement.scale();
		float scaledHeight = height * placement.scale();
		float left = clamp(x, screenWidth - scaledWidth);
		float top = clamp(y, screenHeight - scaledHeight);
		HudAnchor anchor = HudAnchor.nearest(left + scaledWidth / 2, top + scaledHeight / 2, screenWidth, screenHeight);
		int offsetX = Math.round(left + anchor.fractionX() * scaledWidth - anchor.fractionX() * screenWidth);
		int offsetY = Math.round(top + anchor.fractionY() * scaledHeight - anchor.fractionY() * screenHeight);
		return placement.movedTo(anchor, offsetX, offsetY);
	}

	private static float clamp(float value, float max) {
		return Math.max(0, Math.min(value, Math.max(0, max)));
	}
}
