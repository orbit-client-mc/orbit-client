package me.hazch.pvpclient.performance.profiler;

import java.util.EnumMap;
import java.util.Map;
import java.util.StringJoiner;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Where a resource reload spends its time, logged once when it ends: a pack switch on the render thread is a few seconds of a
 * frozen game, and the sampling profilers see too little of that thread on Windows to split it. Stages nest (the atlas is part of
 * the models, decoding is part of the atlas and the textures), so they are listed, not summed. Only the thread that began
 * the reload is timed: work handed to other threads shows up as the time spent waiting for it.
 */
public final class ReloadTimes {

	/** One timed piece of a reload, with the label it is logged under. */
	public enum Stage {
		MODELS("modelos (total)"),
		MODEL_FILES("modelos: leer json"),
		ATLAS("atlas (total)"),
		SPRITE_PIXELS("atlas: píxeles de sprites"),
		MIPMAPS("atlas: mipmaps"),
		PNG_WAIT("atlas: esperar PNG en paralelo"),
		ITEM_MODELS("modelos de ítems generados"),
		BAKE_ITEMS("modelos: hornear ítems"),
		TEXTURES("texturas sueltas"),
		PNG_DECODE("decodificar PNG (todas)"),
		SOUNDS("sonidos");

		private final String label;

		Stage(String label) {
			this.label = label;
		}
	}

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Profiler");
	private static final double NANOS_PER_MILLI = 1_000_000.0;

	private static final Map<Stage, Long> NANOS = new EnumMap<>(Stage.class);
	private static int depth;
	private static Thread owner;

	private ReloadTimes() {
	}

	public static void begin() {
		if (depth == 0) {
			NANOS.clear();
			owner = Thread.currentThread();
		}
		if (Thread.currentThread() == owner) {
			depth++;
		}
	}

	public static void add(Stage stage, long nanos) {
		if (depth > 0 && Thread.currentThread() == owner) {
			NANOS.merge(stage, nanos, Long::sum);
		}
	}

	/** End of the reload started by {@link #begin}: logs the stages if this was the outermost one. */
	public static void end(long totalNanos) {
		if (Thread.currentThread() != owner || --depth > 0) {
			return;
		}
		owner = null;
		LOGGER.info("Resource reload took {} ms: {}", millis(totalNanos), describe(NANOS));
		NANOS.clear();
	}

	static String describe(Map<Stage, Long> nanos) {
		StringJoiner parts = new StringJoiner(", ");
		for (Stage stage : Stage.values()) {
			Long value = nanos.get(stage);
			if (value != null) {
				parts.add(stage.label + " " + millis(value) + " ms");
			}
		}
		return parts.toString();
	}

	private static long millis(long nanos) {
		return Math.round(nanos / NANOS_PER_MILLI);
	}
}
