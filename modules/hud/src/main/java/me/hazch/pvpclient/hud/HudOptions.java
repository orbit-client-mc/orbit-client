package me.hazch.pvpclient.hud;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.hud.element.ArmorElement;
import me.hazch.pvpclient.hud.element.CoordinatesElement;
import me.hazch.pvpclient.hud.element.EffectsElement;
import me.hazch.pvpclient.hud.element.FpsElement;
import me.hazch.pvpclient.hud.element.KeystrokesElement;

/**
 * Options of the HUD elements, stored under {@code "hud"} in {@code pvpclient.json}. Where each element is and
 * whether it shows is in {@code pvpclient-hud.json} instead.
 */
public final class HudOptions {

	public static final List<Option<?>> ALL = Stream.of(FpsElement.options(), KeystrokesElement.options(),
		CoordinatesElement.options(), ArmorElement.options(), EffectsElement.options())
		.flatMap(List::stream)
		.toList();

	private HudOptions() {
	}
}
