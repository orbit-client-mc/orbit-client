package me.hazch.pvpclient.visual.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What a run says about itself: a few lines for the log and a JSON file. The file keeps what the run was done with (pack, options,
 * vsync, whether the world was generated in it), because two runs are only worth comparing when those are the same, and the
 * warnings say when they are not.
 *
 * <p>Numbers are written with {@link Locale#ROOT}: a Spanish {@code %.2f} writes {@code 10,90}, which is not JSON.
 */
public final class BenchReport {

	static final int SCHEMA = 1;
	/** The first quarter this much slower than the rest means the world was still settling when the measure began. */
	static final double SETTLING_RATIO = 1.15;

	/** What the run was done with. {@code pack} is null for none. */
	public record Meta(String label, String when, String pack, boolean packRunning, List<String> overrides, boolean shadowReuse,
			int shadowReuseFrames, boolean effectsWithPack, boolean vsync, int renderDistance, int width, int height, boolean gpuTimers,
			boolean primingRun, boolean truncated, long seed, int stands, int warmupSeconds, int framesAsked, String gpu) {

		public Meta {
			overrides = List.copyOf(overrides);
		}
	}

	private BenchReport() {
	}

	/** Why this run may not be worth comparing; empty when nothing is wrong. */
	static List<String> warnings(Meta meta, FrameStats stats) {
		List<String> warnings = new ArrayList<>();
		if (meta.primingRun()) {
			warnings.add("this run generated the world, so it was still loading chunks: do not compare it, run again");
		}
		if (meta.truncated()) {
			warnings.add("the game was too slow to draw " + meta.framesAsked() + " frames in a fair time: only " + stats.frames() + " were measured");
		}
		if (meta.vsync()) {
			warnings.add("vsync is on: frame times gather around the refresh of the monitor; turn it off for a fair comparison");
		}
		if (meta.gpuTimers()) {
			warnings.add("the GPU timers are on and cost a little; use the same setting in both runs");
		}
		if (settling(stats)) {
			warnings.add("the first quarter of the run was slower than the rest: the world was still settling; use a longer warmup");
		}
		return List.copyOf(warnings);
	}

	/** The lines for the log. */
	public static List<String> summary(Meta meta, FrameStats stats) {
		List<String> lines = new ArrayList<>();
		lines.add(String.format(Locale.ROOT, "BENCH RESULT label=%s pack=%s frames=%d seconds=%.1f", meta.label(),
			meta.pack() == null ? "none" : meta.pack(), stats.frames(), stats.seconds()));
		lines.add(String.format(Locale.ROOT, "BENCH RESULT mean %.3f ms (%.1f fps) | p50 %.3f | p95 %.3f | p99 %.3f | 1%% low %.1f fps | min %.3f | max %.3f",
			stats.meanMs(), stats.meanFps(), stats.p50Ms(), stats.p95Ms(), stats.p99Ms(), stats.lowFps(), stats.minMs(), stats.maxMs()));
		lines.add("BENCH RESULT quarters (ms): " + quarters(stats));
		lines.add(String.format(Locale.ROOT, "BENCH RESULT shadowReuse=%s/%d effectsWithPack=%s vsync=%s renderDistance=%d gpuTimers=%s overrides=%s",
			meta.shadowReuse(), meta.shadowReuseFrames(), meta.effectsWithPack(), meta.vsync(), meta.renderDistance(), meta.gpuTimers(), meta.overrides()));
		for (String warning : warnings(meta, stats)) {
			lines.add("BENCH WARNING " + warning);
		}
		return List.copyOf(lines);
	}

	public static String json(Meta meta, FrameStats stats) {
		StringBuilder out = new StringBuilder(1024).append("{\n");
		field(out, "schema", String.valueOf(SCHEMA));
		field(out, "label", quote(meta.label()));
		field(out, "when", quote(meta.when()));
		field(out, "pack", meta.pack() == null ? "null" : quote(meta.pack()));
		field(out, "packRunning", String.valueOf(meta.packRunning()));
		field(out, "gpu", meta.gpu() == null ? "null" : quote(meta.gpu()));
		field(out, "overrides", array(meta.overrides().stream().map(BenchReport::quote).toList()));
		field(out, "shadowReuse", String.valueOf(meta.shadowReuse()));
		field(out, "shadowReuseFrames", String.valueOf(meta.shadowReuseFrames()));
		field(out, "effectsWithPack", String.valueOf(meta.effectsWithPack()));
		field(out, "vsync", String.valueOf(meta.vsync()));
		field(out, "renderDistance", String.valueOf(meta.renderDistance()));
		field(out, "width", String.valueOf(meta.width()));
		field(out, "height", String.valueOf(meta.height()));
		field(out, "gpuTimers", String.valueOf(meta.gpuTimers()));
		field(out, "seed", String.valueOf(meta.seed()));
		field(out, "stands", String.valueOf(meta.stands()));
		field(out, "warmupSeconds", String.valueOf(meta.warmupSeconds()));
		field(out, "framesAsked", String.valueOf(meta.framesAsked()));
		field(out, "primingRun", String.valueOf(meta.primingRun()));
		field(out, "truncated", String.valueOf(meta.truncated()));
		field(out, "frames", String.valueOf(stats.frames()));
		field(out, "seconds", number(stats.seconds()));
		field(out, "meanMs", number(stats.meanMs()));
		field(out, "meanFps", number(stats.meanFps()));
		field(out, "p50Ms", number(stats.p50Ms()));
		field(out, "p95Ms", number(stats.p95Ms()));
		field(out, "p99Ms", number(stats.p99Ms()));
		field(out, "lowFps1Percent", number(stats.lowFps()));
		field(out, "minMs", number(stats.minMs()));
		field(out, "maxMs", number(stats.maxMs()));
		field(out, "quarterMeansMs", array(stats.quarterMeansMs().stream().map(BenchReport::number).toList()));
		out.append("  \"warnings\": ").append(array(warnings(meta, stats).stream().map(BenchReport::quote).toList())).append('\n');
		return out.append("}\n").toString();
	}

	static String quote(String text) {
		StringBuilder out = new StringBuilder(text.length() + 2).append('"');
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			switch (c) {
				case '"' -> out.append("\\\"");
				case '\\' -> out.append("\\\\");
				case '\n' -> out.append("\\n");
				case '\r' -> out.append("\\r");
				case '\t' -> out.append("\\t");
				default -> {
					if (c < 0x20) {
						out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
					} else {
						out.append(c);
					}
				}
			}
		}
		return out.append('"').toString();
	}

	private static boolean settling(FrameStats stats) {
		List<Double> quarters = stats.quarterMeansMs();
		if (stats.frames() < 4 * 4) {
			return false;
		}
		double rest = (quarters.get(1) + quarters.get(2) + quarters.get(3)) / 3.0;
		return rest > 0.0 && quarters.get(0) > rest * SETTLING_RATIO;
	}

	private static String quarters(FrameStats stats) {
		return String.join(" ", stats.quarterMeansMs().stream().map(BenchReport::number).toList());
	}

	private static String number(double value) {
		return String.format(Locale.ROOT, "%.3f", value);
	}

	private static String array(List<String> items) {
		return "[" + String.join(", ", items) + "]";
	}

	private static void field(StringBuilder out, String name, String rawValue) {
		out.append("  \"").append(name).append("\": ").append(rawValue).append(",\n");
	}
}
