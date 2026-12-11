package me.hazch.pvpclient.shader.program;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import me.hazch.pvpclient.shader.shadow.ShadowMatrices;

/**
 * The numbers a pack sets for the renderer with {@code const float} and {@code const int} lines in its programs
 * ({@code sunPathRotation}, {@code shadowDistance}, the smoothing half-lives...). Anything it does not set has OptiFine's
 * default. The first declaration found wins.
 */
public final class PackConstants {

	public static final float DEFAULT_SUN_PATH_ROTATION = 0.0F;
	public static final float DEFAULT_SHADOW_DISTANCE = 128.0F;
	public static final float DEFAULT_EYE_BRIGHTNESS_HALFLIFE = 10.0F;
	public static final float DEFAULT_CENTER_DEPTH_HALFLIFE = 1.0F;
	public static final float DEFAULT_WETNESS_HALFLIFE = 600.0F;
	public static final float DEFAULT_DRYNESS_HALFLIFE = 200.0F;
	public static final int DEFAULT_SHADOW_MAP_RESOLUTION = 1024;
	public static final int DEFAULT_NOISE_TEXTURE_RESOLUTION = 256;

	/** A pack declares a handful; a hostile file could declare millions of different names. */
	private static final int MAX_CONSTANTS = 256;
	private static final int MAX_VALUE_CHARS = 40;
	private static final Pattern DECLARATION = Pattern.compile(
		"^[ \\t]*(?:/\\*+[ \\t]*)?(?:const[ \\t]+)?(?:int|float)[ \\t]+([A-Za-z0-9_]{1,40})[ \\t]*=[ \\t]*(" + Numbers.FLOAT + ")[fF]?[ \\t]*;",
		Pattern.MULTILINE);

	private final Map<String, Float> values;

	private PackConstants(Map<String, Float> values) {
		this.values = Map.copyOf(values);
	}

	public static PackConstants defaults() {
		return new PackConstants(Map.of());
	}

	public static PackConstants parse(Iterable<String> sources) {
		Map<String, Float> values = new HashMap<>();
		for (String source : sources) {
			Matcher matcher = DECLARATION.matcher(source);
			while (matcher.find() && values.size() < MAX_CONSTANTS) {
				if (matcher.group(2).length() > MAX_VALUE_CHARS) {
					continue;
				}
				float value = Float.parseFloat(matcher.group(2));
				// 1e999 reads as infinity: a value that is not a number to work with is as good as one that is not there.
				if (Float.isFinite(value)) {
					values.putIfAbsent(matcher.group(1), value);
				}
			}
		}
		return new PackConstants(values);
	}

	public float sunPathRotation() {
		return get("sunPathRotation", DEFAULT_SUN_PATH_ROTATION);
	}

	/** The half size of the box the shadow map covers, in blocks. */
	public float shadowDistance() {
		return get("shadowDistance", DEFAULT_SHADOW_DISTANCE);
	}

	/** The size of a cell of the grid the shadow map snaps to; 0 turns the snapping off. */
	public float shadowIntervalSize() {
		return get("shadowIntervalSize", ShadowMatrices.DEFAULT_INTERVAL);
	}

	public float eyeBrightnessHalflife() {
		return get("eyeBrightnessHalflife", DEFAULT_EYE_BRIGHTNESS_HALFLIFE);
	}

	public float centerDepthHalflife() {
		return get("centerDepthHalflife", DEFAULT_CENTER_DEPTH_HALFLIFE);
	}

	public float wetnessHalflife() {
		return get("wetnessHalflife", DEFAULT_WETNESS_HALFLIFE);
	}

	public float drynessHalflife() {
		return get("drynessHalflife", DEFAULT_DRYNESS_HALFLIFE);
	}

	public int shadowMapResolution() {
		return (int) get("shadowMapResolution", DEFAULT_SHADOW_MAP_RESOLUTION);
	}

	public int noiseTextureResolution() {
		return (int) get("noiseTextureResolution", DEFAULT_NOISE_TEXTURE_RESOLUTION);
	}

	private float get(String name, float fallback) {
		return values.getOrDefault(name, fallback);
	}
}
