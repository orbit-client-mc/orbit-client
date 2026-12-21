package me.hazch.pvpclient.visual;

import me.hazch.pvpclient.core.config.ClientConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Vector2i;
import org.joml.Vector2ic;

/** What the tooltip mixins call. Does nothing while the card is off. Client thread only. */
public final class LongTooltips {
	private static final int BAR_COLOR = 0xB0FFFFFF;
	private static final TooltipScroll SCROLL = new TooltipScroll();
	/** The bar of the tooltip being drawn, between {@link #place} and {@link #drawBar}. */
	private static TooltipScroll.Placement pending;
	private static int barLeft;

	private LongTooltips() {
	}

	public static void hover(Object item) {
		SCROLL.hover(item);
	}

	public static Vector2ic place(Vector2ic gamePosition, int width, int height, int screenHeight) {
		pending = null;
		if (!ClientConfig.get(ModernVisualOptions.TOOLTIP_SCROLL)) {
			return gamePosition;
		}
		TooltipScroll.Placement placement = SCROLL.place(height, screenHeight, gamePosition.y());
		if (placement.hasBar()) {
			pending = placement;
			// Inside the tooltip's right padding, past its longest line.
			barLeft = gamePosition.x() + width + 1;
		}
		return new Vector2i(gamePosition.x(), placement.top());
	}

	public static void drawBar(GuiGraphicsExtractor graphics) {
		if (pending == null) {
			return;
		}
		graphics.fill(barLeft, pending.barTop(), barLeft + 1, pending.barBottom(), BAR_COLOR);
		pending = null;
	}

	public static boolean scroll(Object item, double amount) {
		return ClientConfig.get(ModernVisualOptions.TOOLTIP_SCROLL) && SCROLL.scroll(item, amount);
	}
}
