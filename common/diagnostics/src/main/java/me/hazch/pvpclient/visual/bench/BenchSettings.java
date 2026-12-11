package me.hazch.pvpclient.visual.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * What the benchmark run was asked to do, from the Java options on the command line. Nothing here is a game option: the run is
 * meant to be started from a script, to compare two settings in the same scene.
 *
 * <pre>
 * -Dpvpclient.bench=true            turns the run on (without it the whole thing is inert)
 * -Dpvpclient.bench.frames=6000     frames to measure, at least; the run goes on to the end of the lap it is in
 * -Dpvpclient.bench.warmup=45       seconds to hover before measuring, for the terrain and the shaders to settle
 * -Dpvpclient.bench.seed=20261125   the seed of the world, which is also the name of its folder
 * -Dpvpclient.bench.stands=48       armor stands around the spawn, so the shadow pass has entities to draw
 * -Dpvpclient.bench.exit=true       close the game when done
 * -Dpvpclient.bench.label=reuse-off a name for the result file
 * </pre>
 *
 * <p>A value that cannot be read is replaced by the default, and the reason is kept in {@link #warnings()} to be logged.
 */
public record BenchSettings(boolean enabled, int frames, int warmupSeconds, long seed, int stands, boolean exitWhenDone, String label,
		List<String> warnings) {

	static final String PREFIX = "pvpclient.bench";
	static final int DEFAULT_FRAMES = 6000;
	static final int MIN_FRAMES = 300;
	static final int MAX_FRAMES = 200_000;
	static final int DEFAULT_WARMUP_SECONDS = 45;
	static final int MIN_WARMUP_SECONDS = 5;
	static final int MAX_WARMUP_SECONDS = 600;
	static final long DEFAULT_SEED = 20_261_125L;
	static final int DEFAULT_STANDS = 48;
	static final int MAX_STANDS = 200;
	static final int MAX_LABEL = 40;
	private static final int TICKS_PER_SECOND = 20;

	public BenchSettings {
		label = label == null ? "" : label;
		warnings = List.copyOf(warnings);
	}

	public static BenchSettings from(Properties properties) {
		List<String> warnings = new ArrayList<>();
		boolean enabled = Boolean.parseBoolean(properties.getProperty(PREFIX));
		int frames = intIn(properties, "frames", DEFAULT_FRAMES, MIN_FRAMES, MAX_FRAMES, warnings);
		int warmup = intIn(properties, "warmup", DEFAULT_WARMUP_SECONDS, MIN_WARMUP_SECONDS, MAX_WARMUP_SECONDS, warnings);
		int stands = intIn(properties, "stands", DEFAULT_STANDS, 0, MAX_STANDS, warnings);
		long seed = seed(properties, warnings);
		boolean exit = !"false".equalsIgnoreCase(properties.getProperty(PREFIX + ".exit", "true").trim());
		return new BenchSettings(enabled, frames, warmup, seed, stands, exit, cleanLabel(properties.getProperty(PREFIX + ".label")), warnings);
	}

	public int warmupTicks() {
		return warmupSeconds * TICKS_PER_SECOND;
	}

	/** The folder of the world under {@code saves}: the seed is in it, so asking for another seed never reuses the old world. */
	public String worldFolder() {
		return "pvpclient-bench-" + seed;
	}

	private static int intIn(Properties properties, String name, int fallback, int min, int max, List<String> warnings) {
		String text = properties.getProperty(PREFIX + "." + name);
		if (text == null || text.isBlank()) {
			return fallback;
		}
		try {
			int value = Integer.parseInt(text.trim());
			if (value < min || value > max) {
				int clamped = Math.max(min, Math.min(max, value));
				warnings.add(PREFIX + "." + name + "=" + value + " is outside " + min + ".." + max + "; using " + clamped);
				return clamped;
			}
			return value;
		} catch (NumberFormatException e) {
			warnings.add(PREFIX + "." + name + "=" + text + " is not a whole number; using " + fallback);
			return fallback;
		}
	}

	private static long seed(Properties properties, List<String> warnings) {
		String text = properties.getProperty(PREFIX + ".seed");
		if (text == null || text.isBlank()) {
			return DEFAULT_SEED;
		}
		try {
			return Long.parseLong(text.trim());
		} catch (NumberFormatException e) {
			warnings.add(PREFIX + ".seed=" + text + " is not a whole number; using " + DEFAULT_SEED);
			return DEFAULT_SEED;
		}
	}

	/** Letters, digits, dot, dash and underscore only, so the label is safe in a file name. */
	public static String cleanLabel(String text) {
		if (text == null) {
			return "";
		}
		String cleaned = text.trim().replaceAll("[^A-Za-z0-9._-]", "_").toLowerCase(Locale.ROOT);
		return cleaned.length() > MAX_LABEL ? cleaned.substring(0, MAX_LABEL) : cleaned;
	}
}
