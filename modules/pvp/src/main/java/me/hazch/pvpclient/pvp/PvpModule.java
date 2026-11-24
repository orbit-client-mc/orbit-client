package me.hazch.pvpclient.pvp;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Vanilla bugs that hurt PvP: mouse delay (MC-67665), held-item re-equip dips and movement keys lost after
 * closing a screen (visual/input only), plus the optional hit delay removal ({@link PvpOptions}).
 */
public final class PvpModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/PvP");

	@Override
	public String id() {
		return "pvp";
	}

	@Override
	public List<Option<?>> options() {
		return PvpOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(Feature.toggle("removeHitDelay", "Quitar retraso de golpe",
			"Sin la espera de 1.8 después de un golpe al aire.", FeatureCategory.PVP, PvpOptions.REMOVE_HIT_DELAY));
	}

	@Override
	public void initialize() {
		LOGGER.info("PvP fixes active: mouse-delay, reequip, key-resync, removeHitDelay={}",
			ClientConfig.get(PvpOptions.REMOVE_HIT_DELAY));
	}
}
