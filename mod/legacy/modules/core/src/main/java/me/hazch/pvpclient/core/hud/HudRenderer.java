package me.hazch.pvpclient.core.hud;

import me.hazch.pvpclient.core.log.ThrottledLogger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.platform.GlStateManager;
import org.apache.logging.log4j.LogManager;

/**
 * Draws every visible {@link HudElement} at its place, after the vanilla HUD. An element that throws is skipped
 * for that frame and logged (throttled) instead of breaking the rest of the HUD. Render thread only.
 */
public final class HudRenderer {

	private static final ThrottledLogger LOGGER = new ThrottledLogger(LogManager.getLogger("PvPClient/HUD"));

	private HudRenderer() {
	}

	/** Called from {@code GameGui.render} while in a world. */
	public static void renderInGame(Minecraft minecraft) {
		if (minecraft.options.hideGui || minecraft.options.debugEnabled || ClientHud.isEditing()) {
			return;
		}
		Window window = new Window(minecraft);
		for (ModuleHudElement element : ClientHud.elements()) {
			HudPlacement placement = ClientHud.placement(element);
			if (placement.visible()) {
				draw(minecraft, element, placement, window.getWidth(), window.getHeight(), false);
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
	public static HudGeometry.Box draw(Minecraft minecraft, ModuleHudElement element, HudPlacement placement,
			int screenWidth, int screenHeight, boolean preview) {
		HudElement hud = element.element();
		try {
			hud.update(minecraft, preview);
			HudGeometry.Box box = HudGeometry.resolve(placement, width(hud), height(hud), screenWidth, screenHeight);
			render(minecraft, hud, box.x(), box.y(), placement.scale(), placement.anchor().isRight());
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
	public static HudGeometry.Box drawAt(Minecraft minecraft, ModuleHudElement element, float x, float y, float scale,
			boolean alignRight) {
		HudElement hud = element.element();
		try {
			hud.update(minecraft, true);
			render(minecraft, hud, x, y, scale, alignRight);
			return new HudGeometry.Box(x, y, width(hud) * scale, height(hud) * scale);
		} catch (RuntimeException e) {
			LOGGER.warn(element.key(), "HUD element {} failed to draw", element.key(), e);
			return null;
		}
	}

	private static void render(Minecraft minecraft, HudElement hud, float x, float y, float scale, boolean alignRight) {
		GlStateManager.pushMatrix();
		try {
			GlStateManager.translatef(x, y, 0.0F);
			GlStateManager.scalef(scale, scale, 1.0F);
			if (hud.width() > 0 && hud.height() > 0) {
				int inset = hud.frame().inset();
				hud.frame().draw(width(hud), height(hud));
				GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
				GlStateManager.translatef(inset, inset, 0.0F);
			}
			hud.render(minecraft, alignRight);
		} finally {
			GlStateManager.popMatrix();
			GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		}
	}
}
