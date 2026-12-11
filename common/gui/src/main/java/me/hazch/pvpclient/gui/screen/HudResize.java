package me.hazch.pvpclient.gui.screen;

import java.util.Optional;

import me.hazch.pvpclient.core.hud.HudGeometry;
import me.hazch.pvpclient.core.hud.HudPlacement;

/**
 * Resizing a HUD element by dragging a corner: it grows or shrinks in proportion while the opposite corner stays
 * where it is. Arithmetic only; positions of elements are in GUI pixels.
 */
public final class HudResize {

	private static final float ROUNDING = 100.0F;
	/** The share of a side a corner's reach may cover from inside, so a small element can still be dragged. */
	private static final float INSIDE_SHARE = 0.25F;

	/** The corner being dragged. */
	public enum Corner {
		TOP_LEFT(true, true),
		TOP_RIGHT(false, true),
		BOTTOM_LEFT(true, false),
		BOTTOM_RIGHT(false, false);

		private final boolean isLeft;
		private final boolean isTop;

		Corner(boolean isLeft, boolean isTop) {
			this.isLeft = isLeft;
			this.isTop = isTop;
		}

		public boolean isLeft() {
			return isLeft;
		}

		public boolean isTop() {
			return isTop;
		}
	}

	/** The new size factor and where the top-left corner goes. */
	public record Result(float scale, float left, float top) {
	}

	private HudResize() {
	}

	/**
	 * @param box           where the element was when the drag began
	 * @param width         the element's width at scale 1
	 * @param height        its height at scale 1
	 * @param targetX       where the dragged corner is wanted
	 */
	public static Result of(Corner corner, HudGeometry.Box box, float width, float height, float targetX, float targetY,
			float screenWidth, float screenHeight) {
		float fixedX = corner.isLeft() ? box.x() + box.width() : box.x();
		float fixedY = corner.isTop() ? box.y() + box.height() : box.y();
		float reachX = corner.isLeft() ? fixedX - targetX : targetX - fixedX;
		float reachY = corner.isTop() ? fixedY - targetY : targetY - fixedY;
		// The point of the element's diagonal nearest to the pointer.
		float wanted = (reachX * width + reachY * height) / (width * width + height * height);
		float roomX = corner.isLeft() ? fixedX : screenWidth - fixedX;
		float roomY = corner.isTop() ? fixedY : screenHeight - fixedY;
		float limit = Math.min(HudPlacement.MAX_SCALE, Math.min(roomX / width, roomY / height));
		float rounded = Math.round(wanted * ROUNDING) / ROUNDING;
		float scale = Math.max(HudPlacement.MIN_SCALE, Math.min(rounded, limit));
		float left = corner.isLeft() ? fixedX - width * scale : fixedX;
		float top = corner.isTop() ? fixedY - height * scale : fixedY;
		return new Result(scale, left, top);
	}

	/**
	 * The corner of a rectangle within {@code reach} of a point, on each axis. Inside the rectangle the reach is
	 * limited to a quarter of the side.
	 */
	public static Optional<Corner> cornerAt(float x, float y, float width, float height, float pointX, float pointY,
			float reach) {
		for (Corner corner : Corner.values()) {
			float cornerX = corner.isLeft() ? x : x + width;
			float cornerY = corner.isTop() ? y : y + height;
			float inwardsX = corner.isLeft() ? pointX - cornerX : cornerX - pointX;
			float inwardsY = corner.isTop() ? pointY - cornerY : cornerY - pointY;
			if (inwardsX >= -reach && inwardsX <= Math.min(reach, width * INSIDE_SHARE)
					&& inwardsY >= -reach && inwardsY <= Math.min(reach, height * INSIDE_SHARE)) {
				return Optional.of(corner);
			}
		}
		return Optional.empty();
	}
}
