package me.hazch.pvpclient.visual;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;

/** The visual options only 26.3 has, next to the shared {@link VisualOptions}. */
public final class ModernVisualOptions {

	public static final Option.Bool TOOLTIP_SCROLL = Option.bool(VisualOptions.SECTION, "tooltipScroll", true);

	/** Every option of the 26.3 module: {@link #TOOLTIP_SCROLL} and the shared ones. */
	public static final List<Option<?>> ALL = Stream.concat(Stream.<Option<?>>of(TOOLTIP_SCROLL),
		VisualOptions.ALL.stream()).toList();

	private ModernVisualOptions() {
	}
}
