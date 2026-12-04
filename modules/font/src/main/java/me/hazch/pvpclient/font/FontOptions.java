package me.hazch.pvpclient.font;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/** Options of the custom font, stored under {@code "font"} in {@code pvpclient.json}. */
public final class FontOptions {

	private static final String SECTION = "font";

	/** Master switch: off, the font is the game's or the texture pack's. */
	public static final Option.Bool ENABLED = Option.bool(SECTION, "enabled", false);
	public static final Option.Choice<FontFace> FACE = Option.choice(SECTION, "face", FontFace.class, FontFace.GEIST);
	/** Off, a texture pack that brings its own font keeps it. */
	public static final Option.Bool OVERRIDE_PACK = Option.bool(SECTION, "overridePack", false);
	/** Height of the capitals, in percent of 6 of the cell's 8 units; above 115 they would not fit. */
	public static final Option.IntRange SIZE = Option.intRange(SECTION, "size", 80, 115, 100);
	public static final Option.Bool SMOOTH = Option.bool(SECTION, "smooth", true);

	public static final List<Option<?>> ALL = List.of(ENABLED, FACE, OVERRIDE_PACK, SIZE, SMOOTH);

	private FontOptions() {
	}
}
