package me.hazch.pvpclient.performance.profiler;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * In-game answer to "what is eating my frame time". While active it keeps the vanilla profiler recording,
 * and once per second turns its cumulative section times into milliseconds per frame, ranked by self time,
 * plus the render cost of each entity type. The time spent blocked in the buffer swap says whether the GPU
 * (long swap) or the CPU (short swap) is the limit. Everything runs on the render thread.
 */
public final class FrameProfiler {

	private static final long WINDOW_NANOS = 1_000_000_000L;
	private static final int TOP_SECTIONS = 8;
	private static final int TOP_ENTITIES = 5;
	/** Main view and shadow map each have their rows, so twice what one pass needs. */
	private static final int TOP_PARTS = 20;
	private static final String SWAP_SECTION = "display_update";
	/** Share of the frame blocked in the swap above which the GPU is the likely limit. */
	private static final double GPU_BOUND_SHARE = 0.25;
	private static final double NANOS_PER_MILLI = 1_000_000.0;

	/** The overlay is also written to the game log every few windows, to read it without a screenshot. */
	private static final int LOG_EVERY_WINDOWS = 5;
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Profiler");
	private static final EntityTimes ENTITIES = new EntityTimes();
	private static final EntityTimes PARTS = new EntityTimes();

	private static boolean active;
	private static boolean shadowPass;
	private static int windows;
	private static Map<String, Long> previous = Map.of();
	private static long windowStart;
	private static int frames;
	private static List<String> lines = List.of("Perfilador: midiendo...");

	private FrameProfiler() {
	}

	public static boolean isActive() {
		return active;
	}

	/** Turns the overlay on or off; returns the new state. */
	public static boolean toggle() {
		active = !active;
		previous = Map.of();
		frames = 0;
		windows = 0;
		windowStart = System.nanoTime();
		ENTITIES.drain(0);
		PARTS.drain(0);
		shadowPass = false;
		lines = List.of("Perfilador: midiendo...");
		return active;
	}

	public static void recordEntity(Class<?> type, long nanos) {
		ENTITIES.add(type, nanos);
	}

	/** Start of a timed part of a draw, or 0 while the overlay is off so an idle hook costs one read. */
	public static long partStart() {
		return active ? System.nanoTime() : 0L;
	}

	/** Ends a part started with {@link #partStart()}; ignored when that returned 0. */
	public static void recordPart(String label, long start) {
		if (start != 0L) {
			PARTS.add(PartLabels.forPass(label, shadowPass), System.nanoTime() - start);
		}
	}

	/** While true, parts are recorded under their shadow-map row: the pack draws entities a second time there. */
	public static void setShadowPass(boolean inShadowPass) {
		shadowPass = inShadowPass;
	}

	/** Called once per frame, right after the swap, with the profiler's cumulative totals. */
	public static void onFrame(Map<String, Long> totals) {
		frames++;
		long now = System.nanoTime();
		long elapsed = now - windowStart;
		if (elapsed < WINDOW_NANOS) {
			return;
		}
		Map<String, Long> self = SectionTimes.selfTimes(SectionTimes.delta(previous, totals));
		lines = describe(elapsed, frames, self, ENTITIES.drain(TOP_ENTITIES), PARTS.drain(TOP_PARTS));
		if (++windows % LOG_EVERY_WINDOWS == 0) {
			LOGGER.info("Frame profile:\n  {}", String.join("\n  ", lines));
		}
		previous = Map.copyOf(totals);
		frames = 0;
		windowStart = now;
	}

	public static List<String> lines() {
		return lines;
	}

	static List<String> describe(long elapsed, int frames, Map<String, Long> self, List<EntityTimes.Entry> entities,
		List<EntityTimes.Entry> parts) {
		double frameMs = elapsed / NANOS_PER_MILLI / frames;
		double swapMs = swapNanos(self) / NANOS_PER_MILLI / frames;
		double swapShare = frameMs > 0 ? swapMs / frameMs : 0;
		List<String> out = new ArrayList<>();
		out.add(format("Perfilador · %d FPS · %.2f ms/frame", Math.round(1000 / frameMs), frameMs));
		out.add(format("Espera de GPU (swap): %.2f ms (%d%%) → límite: %s", swapMs, Math.round(swapShare * 100),
			swapShare >= GPU_BOUND_SHARE ? "GPU" : "CPU"));
		out.add("Secciones (ms/frame, tiempo propio):");
		for (SectionTimes.Section section : SectionTimes.top(self, frames, TOP_SECTIONS)) {
			out.add(format("  %5.2f  %s", section.nanosPerFrame() / NANOS_PER_MILLI, section.name()));
		}
		out.add("Entidades (ms/frame, cantidad):");
		addRows(out, entities, frames);
		if (!parts.isEmpty()) {
			out.add("Partes (ms/frame, cantidad):");
			addRows(out, parts, frames);
		}
		return List.copyOf(out);
	}

	private static void addRows(List<String> out, List<EntityTimes.Entry> entries, int frames) {
		for (EntityTimes.Entry entry : entries) {
			out.add(format("  %5.2f  %s ×%d", entry.nanos() / NANOS_PER_MILLI / frames, entry.label(),
				Math.round((double) entry.count() / frames)));
		}
	}

	private static long swapNanos(Map<String, Long> self) {
		return self.entrySet().stream()
			.filter(entry -> entry.getKey().endsWith(SWAP_SECTION))
			.mapToLong(Map.Entry::getValue)
			.sum();
	}

	private static String format(String pattern, Object... args) {
		return String.format(Locale.ROOT, pattern, args);
	}
}
