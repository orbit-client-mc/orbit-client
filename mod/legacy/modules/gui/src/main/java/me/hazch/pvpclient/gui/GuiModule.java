package me.hazch.pvpclient.gui;

import java.util.List;

import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The client's own screens: the HUD editor (Right Shift) and, one button away, the module screen. */
public final class GuiModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/GUI");

	@Override
	public String id() {
		return "gui";
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.key("menu", "Menú de Orbit",
				"La tecla que abre el editor del HUD; desde ahí entras a los módulos.",
				FeatureCategory.OTHER, GuiControls::keyName)
				.withKeys(new FeatureKey("open", "Abrir el menú", GuiControls::binding, true)));
	}

	@Override
	public void initialize() {
		GuiControls.install();
		LOGGER.info("GUI active: HUD editor on Right Shift, module screen from it; server list in the pause menu");
	}
}
