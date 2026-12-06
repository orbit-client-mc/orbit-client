package me.hazch.pvpclient.hud;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts the HUD elements draw themselves; keys under {@code text.hud}. */
public final class HudTexts {

	// Facing, alone and with the axis it moves along
	public static final LangText NORTH = LangText.of("text.hud.facing.north", "Norte");
	public static final LangText SOUTH = LangText.of("text.hud.facing.south", "Sur");
	public static final LangText WEST = LangText.of("text.hud.facing.west", "Oeste");
	public static final LangText EAST = LangText.of("text.hud.facing.east", "Este");
	public static final LangText NORTH_AXIS = LangText.of("text.hud.facing.northAxis", "Norte (-Z)");
	public static final LangText SOUTH_AXIS = LangText.of("text.hud.facing.southAxis", "Sur (+Z)");
	public static final LangText WEST_AXIS = LangText.of("text.hud.facing.westAxis", "Oeste (-X)");
	public static final LangText EAST_AXIS = LangText.of("text.hud.facing.eastAxis", "Este (+X)");

	// Coordinates
	public static final LangText BIOME = LangText.of("text.hud.coordinates.biome", "Bioma: {0}");

	private HudTexts() {
	}
}
