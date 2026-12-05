package me.hazch.pvpclient.performance;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.performance.profiler.ProfilerControls;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Stutters, leaks and FPS of vanilla 1.8.9: forced GC on world changes, the dead Twitch integration, Realms
 * notifications, per-frame {@code glGetError}, one thread per skin, per-character text draws, particle
 * collisions with entities, quadratic particle removal and VBOs off by default.
 */
public final class PerformanceModule implements ClientModule {

	/** Dev switch to bring back vanilla GL error logging when debugging rendering. */
	public static final String GL_ERRORS_PROPERTY = "pvpclient.glErrors";

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Performance");

	@Override
	public String id() {
		return "performance";
	}

	@Override
	public List<Option<?>> options() {
		return PerformanceOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.key("profiler", "Perfilador de frames",
				"Muestra cuánto tarda cada parte del frame. La segunda tecla graba 30 segundos.",
				FeatureCategory.HUD, ProfilerControls::keyNames)
				.withKeys(
					new FeatureKey("overlay", "Mostrar u ocultar", ProfilerControls::overlayBinding),
					new FeatureKey("record", "Grabar 30 s", ProfilerControls::recordBinding)),
			Feature.toggle("entityCulling", "Ocultar entidades tapadas",
				"No dibuja jugadores ni mobs que quedan detrás de bloques.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.ENTITY_CULLING),
			Feature.toggle("adaptiveVsync", "VSync adaptativo",
				"Sincroniza solo sobre los Hz del monitor. Se aplica al cambiar el VSync o reiniciar.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.ADAPTIVE_VSYNC),
			Feature.toggle("cachedClouds", "Nubes optimizadas",
				"Construye las nubes una vez y las reutiliza en cada frame.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.CACHED_CLOUDS),
			Feature.toggle("batchedNameTags", "Nametags optimizados",
				"Dibuja los nombres de todos los jugadores de una sola vez.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.BATCHED_NAME_TAGS),
			Feature.toggle("batchedModelQuads", "Entidades simples optimizadas",
				"Marcos, TNT y bloques que caen se dibujan de una vez, no pieza a pieza.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.BATCHED_MODEL_QUADS),
			Feature.toggle("labelOnlyHolograms", "Hologramas ligeros",
				"Los textos flotantes del servidor (armor stands invisibles) dibujan solo su texto.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.LABEL_ONLY_HOLOGRAMS),
			Feature.toggle("batchedText", "Texto optimizado",
				"Envía el texto del HUD y del chat a la GPU de una sola vez.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.BATCHED_TEXT),
			Feature.toggle("batchedChat", "Chat optimizado",
				"Todas las líneas del chat, con su sombra, de una vez. Necesita «Texto optimizado».",
				FeatureCategory.PERFORMANCE, PerformanceOptions.BATCHED_CHAT),
			Feature.toggle("cachedItemModels", "Ítems optimizados",
				"Los ítems en mano, la hotbar y el brillo de encantamiento se arman una vez. Más FPS.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.CACHED_ITEM_MODELS),
			Feature.toggle("lazyItemAnimations", "Animaciones de ítems a demanda",
				"Los ítems animados solo se actualizan mientras se ven. Menos tirones con packs HD.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.LAZY_ITEM_ANIMATIONS),
			Feature.toggle("batchedHumanoids", "Dibujado de jugadores optimizado",
				"Cada jugador y su armadura de una vez, no pieza a pieza. Más FPS con mucha gente.",
				FeatureCategory.PERFORMANCE, PerformanceOptions.BATCHED_HUMANOIDS));
	}

	@Override
	public void initialize() {
		ProfilerControls.install();
		LOGGER.info("Performance fixes active: no-world-gc, twitch-off, realms-notifications-off, gl-errors={}, "
				+ "texture-pool, batchedText={}, particle-collisions, particle-removal, particle-culling, vbo-default, "
				+ "nametag-cache, tab-cache, sidebar-cache, late-input-poll, adaptiveVsync={}, entityCulling={}, batchedNameTags={}, cachedClouds={}, batchedModelQuads={}, labelOnlyHolograms={}, batchedChat={}, cachedItemModels={}, lazyItemAnimations={}, batchedHumanoids={}",
			Boolean.getBoolean(GL_ERRORS_PROPERTY), ClientConfig.get(PerformanceOptions.BATCHED_TEXT),
			ClientConfig.get(PerformanceOptions.ADAPTIVE_VSYNC), ClientConfig.get(PerformanceOptions.ENTITY_CULLING),
			ClientConfig.get(PerformanceOptions.BATCHED_NAME_TAGS), ClientConfig.get(PerformanceOptions.CACHED_CLOUDS),
			ClientConfig.get(PerformanceOptions.BATCHED_MODEL_QUADS), ClientConfig.get(PerformanceOptions.LABEL_ONLY_HOLOGRAMS),
			ClientConfig.get(PerformanceOptions.BATCHED_CHAT), ClientConfig.get(PerformanceOptions.CACHED_ITEM_MODELS),
			ClientConfig.get(PerformanceOptions.LAZY_ITEM_ANIMATIONS), ClientConfig.get(PerformanceOptions.BATCHED_HUMANOIDS));
	}
}
