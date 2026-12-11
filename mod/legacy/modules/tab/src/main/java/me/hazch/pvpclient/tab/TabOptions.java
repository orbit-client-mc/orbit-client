package me.hazch.pvpclient.tab;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/** Options of the player list, stored under {@code "tab"} in {@code pvpclient.json}. */
public final class TabOptions {

	/** What the ping column shows. */
	public enum PingStyle {
		BARS,
		NUMBER,
		NONE
	}

	private static final String SECTION = "tab";
	private static final int MAX_THRESHOLD = 500;
	private static final int DEFAULT_THRESHOLD = 50;

	/** Master switch: off, the list is vanilla's. */
	public static final Option.Bool ENABLED = Option.bool(SECTION, "enabled", false);
	public static final Option.Choice<PingStyle> PING_STYLE = Option.choice(SECTION, "pingStyle", PingStyle.class,
		PingStyle.BARS);
	/** Pings under this many milliseconds are not drawn; 0 draws them all. */
	public static final Option.IntRange HIDE_PING_BELOW = Option.intRange(SECTION, "hidePingBelow", 0, MAX_THRESHOLD,
		DEFAULT_THRESHOLD);
	public static final Option.Bool PING_COLORS = Option.bool(SECTION, "pingColors", true);
	public static final Option.Bool SHOW_HEADS = Option.bool(SECTION, "showHeads", true);
	public static final Option.Bool SHOW_HEADER = Option.bool(SECTION, "showHeader", true);
	public static final Option.Bool SHOW_FOOTER = Option.bool(SECTION, "showFooter", true);

	public static final List<Option<?>> ALL = List.of(ENABLED, PING_STYLE, HIDE_PING_BELOW, PING_COLORS, SHOW_HEADS,
		SHOW_HEADER, SHOW_FOOTER);

	private TabOptions() {
	}
}
