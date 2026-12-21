package me.hazch.pvpclient.scoreboard;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/**
 * Options of the sidebar, stored under {@code "scoreboard"} in {@code pvpclient.json}, declared once for both
 * clients. Where it is, its size and whether our version replaces vanilla's are in the HUD layout. The box and text
 * options are declared by each client's element (they draw), from {@link #SECTION} and the defaults here.
 */
public final class ScoreboardOptions {

	/** The section of {@code pvpclient.json} the sidebar's options live under. */
	public static final String SECTION = "scoreboard";
	/** Vanilla's look by default: black behind the rows... */
	public static final boolean VANILLA_BACKGROUND = true;
	/** ...at this opacity. */
	public static final int VANILLA_OPACITY = 31;
	/** Vanilla's look by default: no space around the rows. */
	public static final int VANILLA_PADDING = 0;
	/** Vanilla's look by default: white text without a shadow. */
	public static final int VANILLA_TEXT_COLOR = 0xFFFFFF;
	public static final boolean VANILLA_TEXT_SHADOW = false;

	/** No sidebar at all, vanilla's or ours. */
	public static final Option.Bool HIDDEN = Option.bool(SECTION, "hidden", false);
	public static final Option.Bool NUMBERS = Option.bool(SECTION, "numbers", true);
	public static final Option.Bool TITLE = Option.bool(SECTION, "title", true);

	/** The options above; a client registers these plus its element's box and text options. */
	public static final List<Option<?>> ALL = List.of(HIDDEN, NUMBERS, TITLE);

	private ScoreboardOptions() {
	}
}
