package me.hazch.pvpclient.gui;

import me.hazch.pvpclient.core.module.ClientModule;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The client's own screens, starting with the module screen (Right Shift, or "Módulos" in the pause menu). */
public final class GuiModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/GUI");

	@Override
	public String id() {
		return "gui";
	}

	@Override
	public void initialize() {
		GuiControls.install();
		LOGGER.info("GUI active: module screen on Right Shift and in the pause menu");
	}
}
