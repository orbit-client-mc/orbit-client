package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.Map;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What a sampler uniform of a pack's program is called, including the names older packs still use. */
public final class SamplerNames {

	private static final Pattern COLOR_TEXTURE = Pattern.compile("colortex(\\d{1,2})");
	private static final Pattern DEPTH_TEXTURE = Pattern.compile("depthtex([0-2])");

	/** The first eight colour buffers under their old names. */
	private static final Map<String, Integer> LEGACY_COLOR = Map.of(
		"gcolor", 0, "gdepth", 1, "gnormal", 2, "composite", 3, "gaux1", 4, "gaux2", 5, "gaux3", 6, "gaux4", 7);

	private SamplerNames() {
	}

	/** The colour buffer a sampler reads ({@code colortex3}, {@code gaux1}...), whatever its number. */
	public static OptionalInt colorBuffer(String name) {
		Integer legacy = LEGACY_COLOR.get(name);
		if (legacy != null) {
			return OptionalInt.of(legacy);
		}
		Matcher matcher = COLOR_TEXTURE.matcher(name);
		return matcher.matches() ? OptionalInt.of(Integer.parseInt(matcher.group(1))) : OptionalInt.empty();
	}

	/** The random picture packs use for noise, which is made once and never changes. */
	public static boolean isNoise(String name) {
		return name.equals("noisetex");
	}

	/**
	 * Whether a sampler reads a shadow map's depth ({@code shadowtex0}, {@code shadowtex1}, or the comparison samplers
	 * {@code shadow} and {@code watershadow}). Packs declare these as plain {@code sampler2D} as often as not.
	 */
	public static boolean isShadowDepth(String name) {
		return name.equals("shadowtex0") || name.equals("shadowtex1") || name.equals("shadow") || name.equals("watershadow");
	}

	/**
	 * Which shadow map a depth sampler reads: 0 is the one with everything that casts a shadow ({@code shadowtex0}, which
	 * {@code shadow} and {@code watershadow} also read), 1 leaves out what is translucent ({@code shadowtex1}).
	 */
	public static OptionalInt shadowDepthIndex(String name) {
		return switch (name) {
			case "shadowtex0", "shadow", "watershadow" -> OptionalInt.of(0);
			case "shadowtex1" -> OptionalInt.of(1);
			default -> OptionalInt.empty();
		};
	}

	/** Which colour buffer of the shadow map a sampler reads: {@code shadowcolor0} ({@code shadowcolor} for short) or {@code shadowcolor1}. */
	public static OptionalInt shadowColorIndex(String name) {
		return switch (name) {
			case "shadowcolor", "shadowcolor0" -> OptionalInt.of(0);
			case "shadowcolor1" -> OptionalInt.of(1);
			default -> OptionalInt.empty();
		};
	}

	/**
	 * The depth texture a sampler reads: 0 is everything, 1 leaves out translucent things, 2 also leaves out what the
	 * player holds. {@code gdepthtex} is the old name of 0.
	 */
	public static OptionalInt depthTexture(String name) {
		if (name.equals("gdepthtex")) {
			return OptionalInt.of(0);
		}
		Matcher matcher = DEPTH_TEXTURE.matcher(name);
		return matcher.matches() ? OptionalInt.of(Integer.parseInt(matcher.group(1))) : OptionalInt.empty();
	}
}
