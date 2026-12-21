package me.hazch.pvpclient.waypoints;

import java.nio.file.Path;
import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.waypoints.render.WaypointRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The player's own waypoints, saved per server and split into profiles, in the same file as on 1.8.9
 * ({@code pvpclient-waypoints.json}).
 */
public final class WaypointsModule implements ClientModule {

	private static final String FILE = "pvpclient-waypoints.json";
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Waypoints");

	@Override
	public String id() {
		return "waypoints";
	}

	@Override
	public List<Option<?>> options() {
		return WaypointOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(Feature.toggle("waypoints", "Waypoints",
				"Marca lugares del mundo; se guardan por servidor y en tus perfiles.",
				FeatureCategory.HUD, WaypointOptions.ENABLED)
			.withSettings(
				Setting.of(WaypointOptions.SHOW_DISTANCE, "Distancia"),
				Setting.of(WaypointOptions.BACKGROUND, "Fondo"),
				Setting.of(WaypointOptions.SIZE, "Tamaño", "%"))
			.withKeys(
				new FeatureKey("add", "Añadir waypoint", WaypointControls::addBinding),
				new FeatureKey("list", "Lista y perfiles", WaypointControls::listBinding),
				new FeatureKey("nextProfile", "Siguiente perfil", WaypointControls::profileBinding)));
	}

	@Override
	public void initialize() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE);
		WaypointSession.install(WaypointStore.load(file, LOGGER));
		WaypointControls.install();
		LevelRenderEvents.COLLECT_SUBMITS.register(WaypointRenderer::submit);
		LOGGER.info("Waypoints module active");
	}
}
