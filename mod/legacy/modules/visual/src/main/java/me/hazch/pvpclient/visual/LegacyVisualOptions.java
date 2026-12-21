package me.hazch.pvpclient.visual;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.visual.post.FocusMode;
import me.hazch.pvpclient.visual.texture.AnisotropyLevel;

/**
 * The visual options only 1.8.9 has, next to the shared {@link VisualOptions}: 1.7 animations, post-processing,
 * textures, labels, colour grading, ambient occlusion, depth of field and shadow reuse.
 */
public final class LegacyVisualOptions {

	private static final String SECTION = VisualOptions.SECTION;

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

	// Screen distractions.
	/** How much of the hurt shake is kept, in percent of vanilla. */
	public static final Option.IntRange HURT_SHAKE = Option.intRange(SECTION, "hurtShake", 0, 100, 0);
	public static final Option.Bool HIDE_VIGNETTE = Option.bool(SECTION, "hideVignette", true);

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

	/** Every option of the 1.8.9 module: the shared ones and the ones above. */
	public static final List<Option<?>> ALL = Stream.concat(VisualOptions.ALL.stream(), Stream.<Option<?>>of(
		OLD_ANIMATIONS, OLD_BLOCK_HIT, OLD_EATING, OLD_BOW, OLD_SWING_WHILE_USING, OLD_ARMOR_DAMAGE, MOTION_BLUR,
		MOTION_BLUR_STRENGTH, FXAA, SHARPEN, SHARPEN_STRENGTH, BLOOM, EFFECTS_WITH_PACK, BLOOM_INTENSITY,
		BLOOM_THRESHOLD, ANISOTROPY, ANISOTROPY_LEVEL, LEGIBLE_LABELS, LABEL_START, LABEL_MAX, FONT_SMOOTH, GRADE,
		GRADE_BRIGHTNESS, GRADE_CONTRAST, GRADE_GAMMA, GRADE_SATURATION, GRADE_VIBRANCE, GRADE_TEMPERATURE,
		GRADE_TINT, HURT_SHAKE, HIDE_VIGNETTE, SSAO, SSAO_INTENSITY, SSAO_RADIUS, SSAO_SAMPLES, DOF, DOF_FOCUS,
		DOF_DISTANCE, DOF_STRENGTH, DOF_RADIUS, DOF_SPEED, DOF_SAMPLES, SHADOW_REUSE, SHADOW_REUSE_FRAMES)).toList();

	private LegacyVisualOptions() {
	}
}
