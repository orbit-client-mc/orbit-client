package me.hazch.pvpclient.core.hud;

import me.hazch.pvpclient.core.log.ThrottledLogger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.apache.logging.log4j.LogManager;

/**
 * Draws every visible {@link HudElement} at its place, after the vanilla HUD. An element that throws is skipped
 * for that frame and logged (throttled) instead of breaking the rest of the HUD. Render thread only.
 */
public final class HudRenderer {

	private static final ThrottledLogger LOGGER = new ThrottledLogger(LogManager.getLogger("PvPClient/HUD"));

	private HudRenderer() {
	}

	/** Called as the last element of the game's HUD, while in a world. */
	public static void renderInGame(Minecraft minecraft, GuiGraphicsExtractor graphics) {
		if (minecraft.gui.hud.isHidden() || minecraft.getDebugOverlay().showDebugScreen() || ClientHud.isEditing()) {
			return;
		}
		for (ModuleHudElement element : ClientHud.elements()) {
			HudPlacement placement = ClientHud.placement(element);
			if (placement.visible()) {
				draw(minecraft, graphics, element, placement, graphics.guiWidth(), graphics.guiHeight(), false);
			}
		}
	}

	/** Width in GUI pixels at scale 1 of what is drawn for the element: its content and the frame around it. */
	public static int width(HudElement element) {
		return element.width() + 2 * inset(element);
	}

	/** Height in GUI pixels at scale 1 of what is drawn for the element: its content and the frame around it. */
	public static int height(HudElement element) {
		return element.height() + 2 * inset(element);
	}

	/** An element with nothing to show gets no box either. */
	private static int inset(HudElement element) {
		return element.width() > 0 && element.height() > 0 ? element.frame().inset() : 0;
	}

	/**
	 * Updates the element and draws it at its place, returning where it was drawn (GUI pixels), or {@code null}
	 * when it failed.
	 */
	public static HudGeometry.Box draw(Minecraft minecraft, GuiGraphicsExtractor graphics, ModuleHudElement element,
			HudPlacement placement, int screenWidth, int screenHeight, boolean preview) {
		HudElement hud = element.element();
		try {
			hud.update(minecraft, preview);
			HudGeometry.Box box = HudGeometry.resolve(placement, width(hud), height(hud), screenWidth, screenHeight);
			render(minecraft, graphics, hud, box.x(), box.y(), placement.scale(), placement.anchor().isRight());
			return box;
		} catch (RuntimeException e) {
			LOGGER.warn(element.key(), "HUD element {} failed to draw", element.key(), e);
			return null;
		}
	}

	/**
	 * Updates the element and draws it with its top-left corner at ({@code x}, {@code y}), which may fall between
	 * GUI pixels (the editor uses this while dragging, so the element follows the mouse smoothly).
	 */
	public static HudGeometry.Box drawAt(Minecraft minecraft, GuiGraphicsExtractor graphics, ModuleHudElement element,
			float x, float y, float scale, boolean alignRight) {
		HudElement hud = element.element();
		try {
			hud.update(minecraft, true);
			render(minecraft, graphics, hud, x, y, scale, alignRight);
			return new HudGeometry.Box(x, y, width(hud) * scale, height(hud) * scale);
		} catch (RuntimeException e) {
			LOGGER.warn(element.key(), "HUD element {} failed to draw", element.key(), e);
			return null;
		}
	}

	private static void render(Minecraft minecraft, GuiGraphicsExtractor graphics, HudElement hud, float x, float y,
			float scale, boolean alignRight) {
		graphics.pose().pushMatrix();
		try {
			graphics.pose().translate(x, y);
			graphics.pose().scale(scale, scale);
			if (hud.width() > 0 && hud.height() > 0) {
				int inset = hud.frame().inset();
				hud.frame().draw(graphics, width(hud), height(hud));
				graphics.pose().translate(inset, inset);
			}
			hud.render(minecraft, graphics, alignRight);
		} finally {
			graphics.pose().popMatrix();
		}
	}
}
