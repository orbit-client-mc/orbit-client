package me.hazch.pvpclient.hud;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.hud.element.ArmorElement;
import me.hazch.pvpclient.hud.element.ClockElement;
import me.hazch.pvpclient.hud.element.CoordinatesElement;
import me.hazch.pvpclient.hud.element.EffectsElement;
import me.hazch.pvpclient.hud.element.FpsElement;
import me.hazch.pvpclient.hud.element.ItemCounterElement;
import me.hazch.pvpclient.hud.element.KeystrokesElement;
import me.hazch.pvpclient.hud.element.MemoryElement;
import me.hazch.pvpclient.hud.element.PotionCounterElement;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The HUD: draws every module's {@link HudElement}s over the vanilla GUI and provides the built-in ones (FPS,
 * keystrokes, coordinates, armor, potion effects,
 * potion and item counters, clock and memory).
 */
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
	public List<HudElement> hudElements() {
		return List.of(new FpsElement(), new KeystrokesElement(), new CoordinatesElement(), new ArmorElement(),
			new EffectsElement(), new PotionCounterElement(), new ItemCounterElement(), new ClockElement(),
			new MemoryElement());
	}

	@Override
	public void initialize() {
		LOGGER.info("HUD active with {} options", HudOptions.ALL.size());
	}
}
