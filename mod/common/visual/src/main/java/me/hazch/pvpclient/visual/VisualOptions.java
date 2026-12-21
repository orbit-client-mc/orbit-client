package me.hazch.pvpclient.visual;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.visual.crosshair.CrosshairStyle;
import me.hazch.pvpclient.visual.freelook.FreelookMode;

/**
 * Options of the visual module that both clients have, stored under {@code "visual"} in {@code pvpclient.json}.
 * Declared once here so the keys, defaults and ranges are the same file on 1.8.9 and 26.3; an option only one client
 * has stays in that client.
 */
public final class VisualOptions {

	/** The section of {@code pvpclient.json} the visual options live under. */
	public static final String SECTION = "visual";

	// Zoom (held key).
	public static final Option.IntRange ZOOM_FACTOR = Option.intRange(SECTION, "zoomFactor", 2, 10, 4);
	public static final Option.Bool ZOOM_SMOOTH = Option.bool(SECTION, "zoomSmooth", true);
	public static final Option.Bool ZOOM_SCROLL = Option.bool(SECTION, "zoomScroll", true);
	public static final Option.Bool ZOOM_SENSITIVITY = Option.bool(SECTION, "zoomSensitivity", true);
	public static final Option.Bool ZOOM_CINEMATIC = Option.bool(SECTION, "zoomCinematic", false);

	/** Off until the player turns it on: some servers forbid freelook (Hypixel among them). */
	public static final Option.Bool FREELOOK = Option.bool(SECTION, "freelook", false);
	public static final Option.Choice<FreelookMode> FREELOOK_MODE =
		Option.choice(SECTION, "freelookMode", FreelookMode.class, FreelookMode.HOLD);
	public static final Option.Bool FREELOOK_INVERT_PITCH = Option.bool(SECTION, "freelookInvertPitch", false);

	// Fog of the normal world (water, lava and blindness fog are never touched, unless a client says so).
	public static final Option.Bool FOG = Option.bool(SECTION, "fog", false);
	public static final Option.Bool FOG_NONE = Option.bool(SECTION, "fogNone", false);
	/** Percent of the render distance where the fog starts / is total. */
	public static final Option.IntRange FOG_START = Option.intRange(SECTION, "fogStart", 0, 95, 75);
	public static final Option.IntRange FOG_END = Option.intRange(SECTION, "fogEnd", 40, 100, 100);

	// Block outline.
	public static final Option.Bool OUTLINE = Option.bool(SECTION, "outline", false);
	public static final Option.Rgb OUTLINE_COLOR = Option.rgb(SECTION, "outlineColor", 0x14C8FF);
	public static final Option.IntRange OUTLINE_OPACITY = Option.intRange(SECTION, "outlineOpacity", 10, 100, 80);
	public static final Option.IntRange OUTLINE_WIDTH = Option.intRange(SECTION, "outlineWidth", 1, 8, 2);
	public static final Option.Bool OUTLINE_RAINBOW = Option.bool(SECTION, "outlineRainbow", false);
	public static final Option.IntRange OUTLINE_FILL = Option.intRange(SECTION, "outlineFill", 0, 60, 0);

	// Crosshair.
	public static final Option.Bool CROSSHAIR = Option.bool(SECTION, "crosshair", false);
	public static final Option.Choice<CrosshairStyle> CROSSHAIR_STYLE =
		Option.choice(SECTION, "crosshairStyle", CrosshairStyle.class, CrosshairStyle.CROSS);
	public static final Option.IntRange CROSSHAIR_SIZE = Option.intRange(SECTION, "crosshairSize", 1, 20, 5);
	public static final Option.IntRange CROSSHAIR_THICKNESS = Option.intRange(SECTION, "crosshairThickness", 1, 6, 1);
	public static final Option.IntRange CROSSHAIR_GAP = Option.intRange(SECTION, "crosshairGap", 0, 12, 2);
	public static final Option.Rgb CROSSHAIR_COLOR = Option.rgb(SECTION, "crosshairColor", 0xFFFFFF);
	public static final Option.IntRange CROSSHAIR_OPACITY = Option.intRange(SECTION, "crosshairOpacity", 10, 100, 100);
	public static final Option.Bool CROSSHAIR_OUTLINE = Option.bool(SECTION, "crosshairOutline", true);
	public static final Option.Bool CROSSHAIR_ON_PLAYER = Option.bool(SECTION, "crosshairOnPlayer", false);
	public static final Option.Rgb CROSSHAIR_PLAYER_COLOR = Option.rgb(SECTION, "crosshairPlayerColor", 0xFF4040);

	// Screen distractions.
	public static final Option.Bool DISTRACTIONS = Option.bool(SECTION, "distractions", false);
	public static final Option.Bool HIDE_WATER_OVERLAY = Option.bool(SECTION, "hideWaterOverlay", true);
	public static final Option.Bool HIDE_PORTAL_OVERLAY = Option.bool(SECTION, "hidePortalOverlay", true);
	public static final Option.Bool HIDE_PUMPKIN = Option.bool(SECTION, "hidePumpkin", false);
	/** How high the fire overlay reaches, in percent of vanilla; 0 hides it. */
	public static final Option.IntRange FIRE_LEVEL = Option.intRange(SECTION, "fireLevel", 0, 100, 40);

	/** The options above; a client registers these plus its own. */
	public static final List<Option<?>> ALL = List.of(
		ZOOM_FACTOR, ZOOM_SMOOTH, ZOOM_SCROLL, ZOOM_SENSITIVITY, ZOOM_CINEMATIC,
		FREELOOK, FREELOOK_MODE, FREELOOK_INVERT_PITCH,
		FOG, FOG_NONE, FOG_START, FOG_END,
		OUTLINE, OUTLINE_COLOR, OUTLINE_OPACITY, OUTLINE_WIDTH, OUTLINE_RAINBOW, OUTLINE_FILL,
		CROSSHAIR, CROSSHAIR_STYLE, CROSSHAIR_SIZE, CROSSHAIR_THICKNESS, CROSSHAIR_GAP, CROSSHAIR_COLOR,
		CROSSHAIR_OPACITY, CROSSHAIR_OUTLINE, CROSSHAIR_ON_PLAYER, CROSSHAIR_PLAYER_COLOR,
		DISTRACTIONS, HIDE_WATER_OVERLAY, HIDE_PORTAL_OVERLAY, HIDE_PUMPKIN, FIRE_LEVEL);

	private VisualOptions() {
	}
}
