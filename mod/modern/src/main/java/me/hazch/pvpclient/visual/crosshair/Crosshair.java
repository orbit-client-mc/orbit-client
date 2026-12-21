package me.hazch.pvpclient.visual.crosshair;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualColors;
import me.hazch.pvpclient.visual.VisualOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;

/**
 * Draws the custom crosshair where the game draws its sprite. Everything else of the vanilla crosshair (when it
 * shows, the attack indicator under it) stays the game's. Client thread only.
 */
public final class Crosshair {

	private static final int OUTLINE_OPACITY = 75;
	private static final CrosshairShapeCache SHAPES = new CrosshairShapeCache();

	private Crosshair() {
	}

	public static boolean enabled() {
		return ClientConfig.get(VisualOptions.CROSSHAIR);
	}

	/** Draws the shape centred where the game centres its own crosshair; sizes are in GUI pixels. */
	public static void draw(GuiGraphicsExtractor graphics) {
		CrosshairShapeCache.Shape shape = SHAPES.get(
			ClientConfig.get(VisualOptions.CROSSHAIR_STYLE), ClientConfig.get(VisualOptions.CROSSHAIR_SIZE),
			ClientConfig.get(VisualOptions.CROSSHAIR_THICKNESS), ClientConfig.get(VisualOptions.CROSSHAIR_GAP));
		int opacity = ClientConfig.get(VisualOptions.CROSSHAIR_OPACITY);
		int centreX = centre(graphics.guiWidth());
		int centreY = centre(graphics.guiHeight());
		if (ClientConfig.get(VisualOptions.CROSSHAIR_OUTLINE)) {
			int outline = VisualColors.argb(0x000000, opacity * OUTLINE_OPACITY / VisualColors.PERCENT);
			fill(graphics, shape.outline(), centreX, centreY, outline);
		}
		fill(graphics, shape.rects(), centreX, centreY, VisualColors.argb(color(), opacity));
	}

	/** The pixel the game's 15-pixel crosshair sprite is centred on. */
	static int centre(int guiSize) {
		return (guiSize - 1) / 2;
	}

	private static int color() {
		boolean onPlayer = ClientConfig.get(VisualOptions.CROSSHAIR_ON_PLAYER)
			&& Minecraft.getInstance().crosshairPickEntity instanceof Player;
		return onPlayer ? ClientConfig.get(VisualOptions.CROSSHAIR_PLAYER_COLOR) : ClientConfig.get(VisualOptions.CROSSHAIR_COLOR);
	}

	private static void fill(GuiGraphicsExtractor graphics, List<CrosshairShape.Rect> rects, int x, int y, int argb) {
		for (int i = 0; i < rects.size(); i++) {
			CrosshairShape.Rect rect = rects.get(i);
			int left = x + rect.x();
			int top = y + rect.y();
			graphics.fill(left, top, left + rect.width(), top + rect.height(), argb);
		}
	}
}
