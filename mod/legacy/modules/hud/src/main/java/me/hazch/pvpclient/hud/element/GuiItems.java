package me.hazch.pvpclient.hud.element;

import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.item.ItemStack;

/** An item icon on the HUD, with the GL state vanilla uses for the hotbar. */
final class GuiItems {

	static final int ICON = 16;

	private GuiItems() {
	}

	static void draw(ItemRenderer renderer, TextRenderer text, ItemStack item, int x, int y) {
		GlStateManager.enableRescaleNormal();
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		Lighting.turnOnGui();
		renderer.renderGuiItem(item, x, y);
		renderer.renderGuiItemDecoration(text, item, x, y);
		Lighting.turnOff();
		GlStateManager.disableRescaleNormal();
		GlStateManager.disableBlend();
	}
}
