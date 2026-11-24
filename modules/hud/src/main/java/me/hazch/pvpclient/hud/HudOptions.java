package me.hazch.pvpclient.hud;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/** Options of the HUD module, stored under {@code "hud"} in {@code pvpclient.json}. */
public final class HudOptions {

	/** Small FPS counter in the top-left corner; hidden while the F3 screen is open (it shows FPS itself). */
	public static final Option.Bool FPS_COUNTER = Option.bool("hud", "fpsCounter", true);

	public static final List<Option<?>> ALL = List.of(FPS_COUNTER);

	private HudOptions() {
	}
}
