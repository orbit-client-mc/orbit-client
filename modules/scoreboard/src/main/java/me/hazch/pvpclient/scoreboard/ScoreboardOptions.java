package me.hazch.pvpclient.scoreboard;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudTextStyle;

/**
 * Options of the sidebar, stored under {@code "scoreboard"} in {@code pvpclient.json}. Where it is, its size and
 * whether our version replaces vanilla's are in the HUD layout.
 */
public final class ScoreboardOptions {

	private static final String SECTION = "scoreboard";
	/** Vanilla's row background is black at this opacity. */
	private static final int VANILLA_OPACITY = 31;

	/** No sidebar at all, vanilla's or ours. */
	public static final Option.Bool HIDDEN = Option.bool(SECTION, "hidden", false);
	public static final Option.Bool NUMBERS = Option.bool(SECTION, "numbers", true);
	public static final Option.Bool TITLE = Option.bool(SECTION, "title", true);
	/** Vanilla's look by default: black behind the rows, no space around them, text without a shadow. */
	static final HudFrame FRAME = HudFrame.of(SECTION, "", true, VANILLA_OPACITY, 0);
	static final HudTextStyle TEXT = HudTextStyle.of(SECTION, "", 0xFFFFFF, false);

	public static final List<Option<?>> ALL = Stream.of(List.<Option<?>>of(HIDDEN, NUMBERS, TITLE), FRAME.options(),
		TEXT.options()).<Option<?>>flatMap(List::stream).toList();

	private ScoreboardOptions() {
	}
}
