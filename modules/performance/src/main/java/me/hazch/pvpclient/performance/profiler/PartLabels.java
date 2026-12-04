package me.hazch.pvpclient.performance.profiler;

import java.util.HashMap;
import java.util.Map;

/** Row labels of the profiler's "Partes" block; one string per class, so timing a layer allocates nothing. */
public final class PartLabels {

	public static final String PLAYER_MODEL = "jugador: modelo";
	public static final String PLAYER_ANIMATION = "jugador: animación";
	public static final String PLAYER_LAYERS = "jugador: capas (total)";
	public static final String PLAYER_NAME_TAG = "jugador: etiqueta (encola)";
	public static final String CHAT = "chat: render";
	public static final String CHAT_TEXT = "chat: formato de línea";
	public static final String CHAT_LINE = "chat: dibujo de línea";
	public static final String SHADOW_PLAYERS = "sombra: jugadores (total)";
	public static final String SHADOW_OTHERS = "sombra: otras entidades (total)";

	private static final String SHADOW_PREFIX = "sombra · ";

	private static final ClassValue<String> LAYERS = new ClassValue<>() {
		@Override
		protected String computeValue(Class<?> type) {
			return "capa " + type.getSimpleName();
		}
	};

	/** Render thread only, like the profiler that uses it. */
	private static final Map<String, String> SHADOW_LABELS = new HashMap<>();

	private PartLabels() {
	}

	public static String layer(Class<?> layerType) {
		return LAYERS.get(layerType);
	}

	/** The row of {@code label} for the pass it was timed in: the shader pack's shadow map is told apart from the main view. */
	public static String forPass(String label, boolean shadowPass) {
		return shadowPass ? SHADOW_LABELS.computeIfAbsent(label, name -> SHADOW_PREFIX + name) : label;
	}
}
