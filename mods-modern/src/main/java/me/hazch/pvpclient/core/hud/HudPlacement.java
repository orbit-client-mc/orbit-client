package me.hazch.pvpclient.core.hud;

import java.util.Objects;

/**
 * Where a HUD element is drawn and whether it is shown: an {@link HudAnchor}, the offset from it in GUI pixels
 * and a size factor. Immutable; the {@code with…} methods return changed copies.
 */
public record HudPlacement(boolean visible, HudAnchor anchor, int x, int y, float scale) {

	public static final float MIN_SCALE = 0.5F;
	public static final float MAX_SCALE = 3.0F;
	/** Offsets beyond this are corrupt data, not a placement on any real screen. */
	public static final int MAX_OFFSET = 10_000;

	public HudPlacement {
		Objects.requireNonNull(anchor, "anchor");
		if (Float.isNaN(scale)) {
			throw new IllegalArgumentException("scale is NaN");
		}
		scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
		x = Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, x));
		y = Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, y));
	}

	public static HudPlacement at(HudAnchor anchor, int x, int y) {
		return new HudPlacement(true, anchor, x, y, 1.0F);
	}

	public HudPlacement hidden() {
		return new HudPlacement(false, anchor, x, y, scale);
	}

	public HudPlacement withVisible(boolean shown) {
		return new HudPlacement(shown, anchor, x, y, scale);
	}

	public HudPlacement withScale(float factor) {
		return new HudPlacement(visible, anchor, x, y, factor);
	}

	public HudPlacement movedTo(HudAnchor newAnchor, int newX, int newY) {
		return new HudPlacement(visible, newAnchor, newX, newY, scale);
	}
}
