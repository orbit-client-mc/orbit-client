package me.hazch.pvpclient.visual;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.visual.crosshair.CrosshairStyle;
import me.hazch.pvpclient.visual.freelook.FreelookMode;
import me.hazch.pvpclient.visual.post.FocusMode;
import me.hazch.pvpclient.visual.texture.AnisotropyLevel;

/** Options of the visual module, stored under {@code "visual"} in {@code pvpclient.json}. */
public final class VisualOptions {

	private static final String SECTION = "visual";

	// 1.7 animations.
	public static final Option.Bool OLD_ANIMATIONS = Option.bool(SECTION, "oldAnimations", false);
	/** The sword keeps swinging while blocking. */
	public static final Option.Bool OLD_BLOCK_HIT = Option.bool(SECTION, "oldBlockHit", true);
	/** Food and potions keep swinging while being used. */
	public static final Option.Bool OLD_EATING = Option.bool(SECTION, "oldEating", true);
	/** The bow keeps swinging while drawn. */
	public static final Option.Bool OLD_BOW = Option.bool(SECTION, "oldBow", true);
	/** Holding attack on a block while using an item swings the arm (seen only by you). */
	public static final Option.Bool OLD_SWING_WHILE_USING = Option.bool(SECTION, "oldSwingWhileUsing", true);
	/** Armour turns red with the player when hurt. */
	public static final Option.Bool OLD_ARMOR_DAMAGE = Option.bool(SECTION, "oldArmorDamage", true);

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

	// Post-processing.
	public static final Option.Bool MOTION_BLUR = Option.bool(SECTION, "motionBlur", false);
	public static final Option.IntRange MOTION_BLUR_STRENGTH = Option.intRange(SECTION, "motionBlurStrength", 10, 90, 40);
	public static final Option.Bool FXAA = Option.bool(SECTION, "fxaa", false);
	public static final Option.Bool SHARPEN = Option.bool(SECTION, "sharpen", false);
	public static final Option.IntRange SHARPEN_STRENGTH = Option.intRange(SECTION, "sharpenStrength", 0, 100, 50);
	public static final Option.Bool BLOOM = Option.bool(SECTION, "bloom", false);
	/** Whether the effects below run on top of a shader pack; off, the pack alone decides how the picture looks. */
	public static final Option.Bool EFFECTS_WITH_PACK = Option.bool(SECTION, "effectsWithPack", false);
	public static final Option.IntRange BLOOM_INTENSITY = Option.intRange(SECTION, "bloomIntensity", 5, 100, 35);
	public static final Option.IntRange BLOOM_THRESHOLD = Option.intRange(SECTION, "bloomThreshold", 40, 95, 75);

	// Textures.
	public static final Option.Bool ANISOTROPY = Option.bool(SECTION, "anisotropy", false);
	public static final Option.Choice<AnisotropyLevel> ANISOTROPY_LEVEL =
		Option.choice(SECTION, "anisotropyLevel", AnisotropyLevel.class, AnisotropyLevel.X8);

	// Name tags and holograms.
	public static final Option.Bool LEGIBLE_LABELS = Option.bool(SECTION, "legibleLabels", false);
	/** Blocks from the camera at which labels start growing. */
	public static final Option.IntRange LABEL_START = Option.intRange(SECTION, "labelStart", 4, 40, 10);
	/** Ceiling of the growth, in percent of the vanilla size. */
	public static final Option.IntRange LABEL_MAX = Option.intRange(SECTION, "labelMax", 110, 250, 150);
	public static final Option.Bool FONT_SMOOTH = Option.bool(SECTION, "fontSmooth", true);

	// Colour and tone.
	public static final Option.Bool GRADE = Option.bool(SECTION, "grade", false);
	public static final Option.IntRange GRADE_BRIGHTNESS = Option.intRange(SECTION, "gradeBrightness", -50, 50, 0);
	public static final Option.IntRange GRADE_CONTRAST = Option.intRange(SECTION, "gradeContrast", 50, 150, 100);
	public static final Option.IntRange GRADE_GAMMA = Option.intRange(SECTION, "gradeGamma", 50, 200, 100);
	public static final Option.IntRange GRADE_SATURATION = Option.intRange(SECTION, "gradeSaturation", 0, 200, 100);
	public static final Option.IntRange GRADE_VIBRANCE = Option.intRange(SECTION, "gradeVibrance", 0, 100, 0);
	public static final Option.IntRange GRADE_TEMPERATURE = Option.intRange(SECTION, "gradeTemperature", -100, 100, 0);
	public static final Option.IntRange GRADE_TINT = Option.intRange(SECTION, "gradeTint", -100, 100, 0);

	// Fog of the normal world (water, lava and blindness fog are never touched, except by "no fog" where noted).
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
	/** How much of the hurt shake is kept, in percent of vanilla. */
	public static final Option.IntRange HURT_SHAKE = Option.intRange(SECTION, "hurtShake", 0, 100, 0);
	public static final Option.Bool HIDE_VIGNETTE = Option.bool(SECTION, "hideVignette", true);
	public static final Option.Bool HIDE_WATER_OVERLAY = Option.bool(SECTION, "hideWaterOverlay", true);
	public static final Option.Bool HIDE_PORTAL_OVERLAY = Option.bool(SECTION, "hidePortalOverlay", true);
	public static final Option.Bool HIDE_PUMPKIN = Option.bool(SECTION, "hidePumpkin", false);
	/** How high the fire overlay reaches, in percent of vanilla; 0 hides it. */
	public static final Option.IntRange FIRE_LEVEL = Option.intRange(SECTION, "fireLevel", 0, 100, 40);

	// Ambient occlusion (needs the depth of the world).
	public static final Option.Bool SSAO = Option.bool(SECTION, "ssao", false);
	public static final Option.IntRange SSAO_INTENSITY = Option.intRange(SECTION, "ssaoIntensity", 10, 100, 60);
	/** Reach of the occlusion, in tenths of a block. */
	public static final Option.IntRange SSAO_RADIUS = Option.intRange(SECTION, "ssaoRadius", 2, 40, 8);
	public static final Option.IntRange SSAO_SAMPLES = Option.intRange(SECTION, "ssaoSamples", 4, 16, 10);

	// Depth of field (needs the depth of the world).
	public static final Option.Bool DOF = Option.bool(SECTION, "dof", false);
	public static final Option.Choice<FocusMode> DOF_FOCUS =
		Option.choice(SECTION, "dofFocus", FocusMode.class, FocusMode.AUTO);
	/** Focus distance in blocks when the focus is fixed. */
	public static final Option.IntRange DOF_DISTANCE = Option.intRange(SECTION, "dofDistance", 1, 120, 12);
	public static final Option.IntRange DOF_STRENGTH = Option.intRange(SECTION, "dofStrength", 5, 100, 60);
	/** Widest blur, in pixels. */
	public static final Option.IntRange DOF_RADIUS = Option.intRange(SECTION, "dofRadius", 2, 12, 6);
	/** How quickly the automatic focus follows what you look at. */
	public static final Option.IntRange DOF_SPEED = Option.intRange(SECTION, "dofSpeed", 5, 100, 40);
	public static final Option.IntRange DOF_SAMPLES = Option.intRange(SECTION, "dofSamples", 8, 32, 16);

	/** Whether a shader pack's shadow map is drawn only every few frames, the ones between keeping the last map. */
	public static final Option.Bool SHADOW_REUSE = Option.bool(SECTION, "shadowReuse", true);
	/** Every how many frames the map is drawn when it is reused. */
	public static final Option.IntRange SHADOW_REUSE_FRAMES = Option.intRange(SECTION, "shadowReuseFrames", 2, 4, 2);

	public static final List<Option<?>> ALL = List.of(
		OLD_ANIMATIONS, OLD_BLOCK_HIT, OLD_EATING, OLD_BOW, OLD_SWING_WHILE_USING, OLD_ARMOR_DAMAGE,
		ZOOM_FACTOR, ZOOM_SMOOTH, ZOOM_SCROLL, ZOOM_SENSITIVITY, ZOOM_CINEMATIC,
		FREELOOK, FREELOOK_MODE, FREELOOK_INVERT_PITCH,
		MOTION_BLUR, MOTION_BLUR_STRENGTH, FXAA, SHARPEN, SHARPEN_STRENGTH, BLOOM, BLOOM_INTENSITY, BLOOM_THRESHOLD,
		EFFECTS_WITH_PACK,
		ANISOTROPY, ANISOTROPY_LEVEL,
		LEGIBLE_LABELS, LABEL_START, LABEL_MAX, FONT_SMOOTH,
		GRADE, GRADE_BRIGHTNESS, GRADE_CONTRAST, GRADE_GAMMA, GRADE_SATURATION, GRADE_VIBRANCE, GRADE_TEMPERATURE,
		GRADE_TINT,
		FOG, FOG_NONE, FOG_START, FOG_END,
		OUTLINE, OUTLINE_COLOR, OUTLINE_OPACITY, OUTLINE_WIDTH, OUTLINE_RAINBOW, OUTLINE_FILL,
		CROSSHAIR, CROSSHAIR_STYLE, CROSSHAIR_SIZE, CROSSHAIR_THICKNESS, CROSSHAIR_GAP, CROSSHAIR_COLOR,
		CROSSHAIR_OPACITY, CROSSHAIR_OUTLINE, CROSSHAIR_ON_PLAYER, CROSSHAIR_PLAYER_COLOR,
		DISTRACTIONS, HURT_SHAKE, HIDE_VIGNETTE, HIDE_WATER_OVERLAY, HIDE_PORTAL_OVERLAY, HIDE_PUMPKIN, FIRE_LEVEL,
		SSAO, SSAO_INTENSITY, SSAO_RADIUS, SSAO_SAMPLES,
		DOF, DOF_FOCUS, DOF_DISTANCE, DOF_STRENGTH, DOF_RADIUS, DOF_SPEED, DOF_SAMPLES,
		SHADOW_REUSE, SHADOW_REUSE_FRAMES);

	private VisualOptions() {
	}
}
