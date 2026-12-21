package me.hazch.pvpclient.hud;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.hud.element.ArmorElement;
import me.hazch.pvpclient.hud.element.ClockElement;
import me.hazch.pvpclient.hud.element.CoordinatesElement;
import me.hazch.pvpclient.hud.element.EffectsElement;
import me.hazch.pvpclient.hud.element.FpsElement;
import me.hazch.pvpclient.hud.element.ItemCounterElement;
import me.hazch.pvpclient.hud.element.KeystrokesElement;
import me.hazch.pvpclient.hud.element.MemoryElement;
import me.hazch.pvpclient.hud.element.PotionCounterElement;

/**
 * Options of the HUD elements, stored under {@code "hud"} in {@code pvpclient.json}, with the same keys as on 1.8.9.
 * Where each element is and whether it shows is in {@code pvpclient-hud.json} instead.
 */
public final class HudOptions {

	public static final List<Option<?>> ALL = Stream.of(FpsElement.options(), KeystrokesElement.options(),
		CoordinatesElement.options(), ArmorElement.options(), EffectsElement.options(), PotionCounterElement.options(),
		ItemCounterElement.options(), ClockElement.options(), MemoryElement.options())
		.flatMap(List::stream)
		.toList();

	private HudOptions() {
	}
}
