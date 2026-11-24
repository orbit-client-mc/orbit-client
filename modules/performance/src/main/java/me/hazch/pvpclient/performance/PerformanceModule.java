package me.hazch.pvpclient.performance;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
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
	public void initialize() {
		ProfilerControls.install();
		LOGGER.info("Performance fixes active: no-world-gc, twitch-off, realms-notifications-off, gl-errors={}, "
				+ "texture-pool, batchedText={}, particle-collisions, particle-removal, particle-culling, vbo-default, "
				+ "nametag-cache, tab-cache, sidebar-cache, late-input-poll, adaptiveVsync={}, entityCulling={}, batchedNameTags={}, cachedClouds={}",
			Boolean.getBoolean(GL_ERRORS_PROPERTY), ClientConfig.get(PerformanceOptions.BATCHED_TEXT),
			ClientConfig.get(PerformanceOptions.ADAPTIVE_VSYNC), ClientConfig.get(PerformanceOptions.ENTITY_CULLING),
			ClientConfig.get(PerformanceOptions.BATCHED_NAME_TAGS), ClientConfig.get(PerformanceOptions.CACHED_CLOUDS));
	}
}
