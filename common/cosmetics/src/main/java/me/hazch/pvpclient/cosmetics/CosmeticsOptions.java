package me.hazch.pvpclient.cosmetics;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.cosmetics.cape.CapeFraming;

/** Options of the cosmetics module, stored under {@code "cosmetics"} in {@code pvpclient.json}. */
public final class CosmeticsOptions {

	/** Shows the icons. Off, the list is not downloaded either. */
	public static final Option.Bool BADGES = Option.bool("cosmetics", "badges", true);

	/** Draws the picture in the cape folder, if there is one, as the player's own cape. */
	public static final Option.Bool CAPE = Option.bool("cosmetics", "cape", true);

	/** How the picture is placed on the cape: see {@link CapeFraming}. Set in the cape editor. */
	public static final Option.IntRange CAPE_ZOOM = Option.intRange("cosmetics", "capeZoom", CapeFraming.MIN_ZOOM,
		CapeFraming.MAX_ZOOM, CapeFraming.FILL);
	public static final Option.IntRange CAPE_X = Option.intRange("cosmetics", "capeX", 0, CapeFraming.END,
		CapeFraming.MIDDLE);
	public static final Option.IntRange CAPE_Y = Option.intRange("cosmetics", "capeY", 0, CapeFraming.END,
		CapeFraming.MIDDLE);
	public static final Option.Rgb CAPE_BACKGROUND = Option.rgb("cosmetics", "capeBackground", 0x000000);

	public static final List<Option<?>> ALL = List.of(BADGES, CAPE, CAPE_ZOOM, CAPE_X, CAPE_Y, CAPE_BACKGROUND);

	private CosmeticsOptions() {
	}
}
