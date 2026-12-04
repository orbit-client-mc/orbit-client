package me.hazch.pvpclient.window;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/** Options of the game window, stored under {@code "window"} in {@code pvpclient.json}. */
public final class WindowOptions {

	/** A window without a frame that covers the monitor, instead of a framed one. */
	public static final Option.Bool BORDERLESS = Option.bool("window", "borderless", false);

	public static final List<Option<?>> ALL = List.of(BORDERLESS);

	private WindowOptions() {
	}
}
