package me.hazch.pvpclient.hud.element;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** An item icon on the HUD with its count and durability bar, as the hotbar draws it. */
final class GuiItems {

	static final int ICON = 16;

	private GuiItems() {
	}

	static void draw(GuiGraphicsExtractor graphics, Font font, ItemStack item, int x, int y) {
		graphics.item(item, x, y);
		graphics.itemDecorations(font, item, x, y);
	}
}
