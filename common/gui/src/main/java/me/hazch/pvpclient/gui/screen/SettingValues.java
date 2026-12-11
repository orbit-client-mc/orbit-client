package me.hazch.pvpclient.gui.screen;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;

/** Value arithmetic of the settings widgets, kept apart from drawing so it can be tested. */
public final class SettingValues {

	/** Minecraft's chat colours, offered as swatches for colour settings. */
	static final List<Integer> PALETTE = List.of(0xFFFFFF, 0xAAAAAA, 0x555555, 0x000000, 0xFF5555, 0xFFAA00,
		0xFFFF55, 0x55FF55, 0xAA0000, 0xAA00AA, 0x00AA00, 0x00AAAA, 0x55FFFF, 0x5555FF, 0x0000AA, 0xFF55FF);

	private SettingValues() {
	}

	/** Slider position 0..1 to the nearest value of the range. */
	public static int fromFraction(Option.IntRange option, double fraction) {
		double clamped = Math.max(0, Math.min(1, fraction));
		return (int) Math.round(option.min() + clamped * (option.max() - option.min()));
	}

	public static double toFraction(Option.IntRange option, int value) {
		int span = option.max() - option.min();
		return span == 0 ? 0 : Math.max(0, Math.min(1, (value - option.min()) / (double) span));
	}

	public static String hex(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	/** The palette, plus the current colour at the end when it is not one of them (set by hand in the file). */
	public static List<Integer> swatches(int current) {
		if (PALETTE.contains(current)) {
			return PALETTE;
		}
		return Stream.concat(PALETTE.stream(), Stream.of(current)).toList();
	}
}
