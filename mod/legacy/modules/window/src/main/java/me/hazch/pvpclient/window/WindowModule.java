package me.hazch.pvpclient.window;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The game window. F11 already gives SDL3's desktop fullscreen (it never sets an exclusive display mode); this
 * adds a borderless window, which stays an ordinary window to the system, and opens the window as it was last
 * closed.
 */
public final class WindowModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Window");

	@Override
	public String id() {
		return "window";
	}

	@Override
	public List<Option<?>> options() {
		return WindowOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		if (!BorderlessWindow.supported()) {
			return List.of();
		}
		return List.of(
			Feature.toggle("borderless", "Ventana sin bordes",
				"Ventana sin marco que ocupa todo el monitor. No cambia nada en pantalla completa (F11).",
				FeatureCategory.VISUAL, WindowOptions.BORDERLESS));
	}

	@Override
	public void initialize() {
		MinecraftClientEvents.TICK_END.register(BorderlessWindow::tick);
		MinecraftClientEvents.TICK_END.register(minecraft -> WindowMemory.look());
		LOGGER.info("Window module active, SDL backend: {}", BorderlessWindow.supported());
	}
}
