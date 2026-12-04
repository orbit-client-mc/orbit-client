package me.hazch.pvpclient.gui.render;

/** Colours of the client's screens (ARGB): a dark zinc palette in the style of shadcn/ui. */
public final class Theme {

	/** Dims the game behind a panel while keeping it visible. */
	public static final int SCRIM = 0x9909090B;
	public static final int BACKGROUND = 0xFF09090B;
	public static final int CARD = 0xFF0C0C0E;
	public static final int MUTED = 0xFF18181B;
	public static final int SECONDARY = 0xFF27272A;
	public static final int BORDER = 0xFF27272A;
	public static final int BORDER_HOVER = 0xFF3F3F46;
	public static final int RING = 0xFFA1A1AA;
	public static final int SWITCH_OFF = 0xFF3F3F46;
	public static final int FOREGROUND = 0xFFFAFAFA;
	public static final int FOREGROUND_SOFT = 0xFFD4D4D8;
	public static final int MUTED_FOREGROUND = 0xFFA1A1AA;
	public static final int ACCENT = 0xFFFAFAFA;
	public static final int ACCENT_FOREGROUND = 0xFF09090B;
	/** The moon of the Orbit client logo; only the logo uses it. */
	public static final int BRAND_MOON = 0xFF818CF8;
	public static final int WARNING = 0xFFFBBF24;
	public static final int WARNING_BORDER = 0xFF78350F;
	public static final int SHADOW = 0x66000000;
	/** Hairline between the rows of a settings sheet. */
	public static final int DIVIDER = 0xFF1C1C1F;
	/** The chosen segment, over {@link #MUTED}. */
	public static final int SEGMENT_ACTIVE = 0xFF2F2F33;
	/** Centre and snap guides in the HUD editor. */
	public static final int GUIDE = 0x2EFAFAFA;
	public static final int GUIDE_ACTIVE = 0xCCFAFAFA;
	/** Anchor zones, margins and the hotbar while dragging. */
	public static final int GUIDE_FAINT = 0x24FAFAFA;
	/** The anchor zone the dragged element is in. */
	public static final int ZONE = 0x0CFAFAFA;
	/** A guide the dragged element snapped to (rose, visible over any scene). */
	public static final int SNAP = 0xFFF43F5E;
	/** Outline of HUD elements in the editor. */
	public static final int OUTLINE = 0x8CFAFAFA;

	private Theme() {
	}

	/** Linear blend of two ARGB colours, {@code t} from 0 (a) to 1 (b). */
	public static int mix(int a, int b, float t) {
		float k = Math.max(0.0F, Math.min(1.0F, t));
		int result = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int ca = a >>> shift & 0xFF;
			int cb = b >>> shift & 0xFF;
			result |= Math.round(ca + (cb - ca) * k) << shift;
		}
		return result;
	}
}
