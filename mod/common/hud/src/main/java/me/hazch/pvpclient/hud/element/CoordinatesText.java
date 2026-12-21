package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.hud.HudTexts;

/** What the coordinates element says. */
public final class CoordinatesText {

	private static final String SEPARATOR = " | ";

	private CoordinatesText() {
	}

	/**
	 * @param facing     empty to leave it out
	 * @param biome      empty to leave it out
	 * @param valuesOnly without the words that say what each value is
	 */
	public static List<String> lines(int x, int y, int z, boolean showHeight, String facing, String biome, boolean oneLine,
			boolean valuesOnly) {
		List<String> lines = new ArrayList<>(3);
		String position = showHeight ? x + " " + y + " " + z : x + " " + z;
		lines.add(valuesOnly ? position : (showHeight ? "XYZ: " : "XZ: ") + position);
		if (!facing.isEmpty()) {
			lines.add(facing);
		}
		if (!biome.isEmpty()) {
			lines.add(valuesOnly ? biome : HudTexts.BIOME.format(biome));
		}
		return oneLine ? List.of(String.join(SEPARATOR, lines)) : List.copyOf(lines);
	}
}
