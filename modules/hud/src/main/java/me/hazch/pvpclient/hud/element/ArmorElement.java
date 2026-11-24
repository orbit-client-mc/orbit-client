package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Worn armor (helmet first) and the held item, each with its durability. */
public final class ArmorElement implements HudElement {

	/** One column or one row. */
	public enum Layout {
		VERTICAL,
		HORIZONTAL
	}

	static final Option.Choice<Layout> LAYOUT = Option.choice("hud", "armorLayout", Layout.class, Layout.VERTICAL);
	static final Option.Choice<Durability> DURABILITY = Option.choice("hud", "armorDurability", Durability.class,
		Durability.REMAINING);
	static final Option.Bool HELD_ITEM = Option.bool("hud", "armorHeldItem", true);
	static final Option.Bool DURABILITY_COLORS = Option.bool("hud", "armorDurabilityColors", true);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "armor", 0xFFFFFF, false);

	private static final int ICON = 16;
	private static final int ROW = 17;
	private static final int TEXT_GAP = 2;
	private static final int TEXT_OFFSET_Y = 4;
	private static final int SLOT_GAP = 4;
	private static final int ARMOR_SLOTS = 4;

	private final List<ItemStack> items = new ArrayList<>(ARMOR_SLOTS + 1);
	private final List<String> labels = new ArrayList<>(ARMOR_SLOTS + 1);
	/**
	 * Sample items for the editor, made on first use: elements are created while the client starts, before the
	 * item registry exists, and touching {@code Items} then breaks that class for the rest of the game.
	 */
	private List<ItemStack> preview;
	private int width;
	private int height;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(List.of(LAYOUT, DURABILITY, HELD_ITEM, DURABILITY_COLORS));
		options.addAll(STYLE.options());
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "armor";
	}

	@Override
	public String name() {
		return "Armadura";
	}

	@Override
	public String description() {
		return "Armadura y objeto en mano con su durabilidad.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.BOTTOM_RIGHT, -4, -4, 1.0F);
	}

	@Override
	public List<Setting> settings() {
		List<Setting> settings = new ArrayList<>();
		settings.add(Setting.of(LAYOUT, "Disposición", layout -> layout == Layout.VERTICAL ? "Vertical" : "Horizontal"));
		settings.add(Setting.of(DURABILITY, "Durabilidad", Durability::label));
		settings.add(Setting.of(HELD_ITEM, "Objeto en mano"));
		settings.add(Setting.of(DURABILITY_COLORS, "Color según desgaste"));
		settings.addAll(STYLE.settings());
		return List.copyOf(settings);
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		items.clear();
		labels.clear();
		PlayerEntity player = minecraft.player;
		if (player != null) {
			for (int slot = ARMOR_SLOTS - 1; slot >= 0; slot--) {
				addIfPresent(player.inventory.armor[slot]);
			}
			if (ClientConfig.get(HELD_ITEM)) {
				addIfPresent(player.getItemInHand());
			}
		}
		if (items.isEmpty() && preview) {
			List<ItemStack> samples = samples();
			int count = ClientConfig.get(HELD_ITEM) ? samples.size() : ARMOR_SLOTS;
			samples.subList(0, count).forEach(this::addIfPresent);
		}
		Durability durability = ClientConfig.get(DURABILITY);
		TextRenderer text = minecraft.textRenderer;
		int widest = 0;
		int total = 0;
		for (ItemStack item : items) {
			String label = item.isDamageable() ? durability.text(item.getDamage(), item.getMaxDamage()) : "";
			labels.add(label);
			int slotWidth = ICON + (label.isEmpty() ? 0 : TEXT_GAP + text.getWidth(label));
			widest = Math.max(widest, slotWidth);
			total += slotWidth + SLOT_GAP;
		}
		int padding = 2 * STYLE.padding();
		if (ClientConfig.get(LAYOUT) == Layout.VERTICAL) {
			width = widest + padding;
			height = Math.max(ROW, items.size() * ROW) + padding;
		} else {
			width = Math.max(ICON, total - SLOT_GAP) + padding;
			height = ICON + padding;
		}
	}

	private List<ItemStack> samples() {
		if (preview == null) {
			preview = List.of(new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE),
				new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_BOOTS), new ItemStack(Items.DIAMOND_SWORD));
		}
		return preview;
	}

	private void addIfPresent(ItemStack item) {
		if (item != null) {
			items.add(item);
		}
	}

	@Override
	public int width() {
		return width;
	}

	@Override
	public int height() {
		return height;
	}

	@Override
	public void render(Minecraft minecraft, boolean alignRight) {
		STYLE.drawBackground(width, height);
		boolean vertical = ClientConfig.get(LAYOUT) == Layout.VERTICAL;
		boolean colors = ClientConfig.get(DURABILITY_COLORS);
		TextRenderer text = minecraft.textRenderer;
		ItemRenderer renderer = minecraft.getItemRenderer();
		int padding = STYLE.padding();
		int x = padding;
		int y = padding;
		for (int i = 0; i < items.size(); i++) {
			ItemStack item = items.get(i);
			String label = labels.get(i);
			int labelWidth = label.isEmpty() ? 0 : TEXT_GAP + text.getWidth(label);
			int iconX = vertical && alignRight ? width - padding - ICON - labelWidth : x;
			drawItem(renderer, text, item, iconX, y);
			if (!label.isEmpty()) {
				int color = colors && item.isDamageable() ? Durability.color(item.getDamage(), item.getMaxDamage()) : STYLE.color();
				STYLE.drawText(text, label, iconX + ICON + TEXT_GAP, y + TEXT_OFFSET_Y, color);
			}
			if (vertical) {
				y += ROW;
			} else {
				x += ICON + labelWidth + SLOT_GAP;
			}
		}
	}

	private static void drawItem(ItemRenderer renderer, TextRenderer text, ItemStack item, int x, int y) {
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
