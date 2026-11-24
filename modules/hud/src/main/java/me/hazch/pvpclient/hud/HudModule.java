package me.hazch.pvpclient.hud;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** In-game HUD elements drawn over the vanilla GUI. */
public final class HudModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/HUD");

	@Override
	public String id() {
		return "hud";
	}

	@Override
	public List<Option<?>> options() {
		return HudOptions.ALL;
	}

	@Override
	public void initialize() {
		LOGGER.info("HUD active: fpsCounter={}", ClientConfig.get(HudOptions.FPS_COUNTER));
	}
}
