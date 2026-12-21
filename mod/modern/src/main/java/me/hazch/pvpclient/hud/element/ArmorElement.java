package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Worn armor (helmet first) and the held item, each with its durability. */
public final class ArmorElement implements HudElement {

	static final Option.Choice<ItemLayout> LAYOUT = HudElementOptions.ARMOR_LAYOUT;
	static final Option.Choice<Durability> DURABILITY = HudElementOptions.ARMOR_DURABILITY;
	static final Option.Bool HELD_ITEM = HudElementOptions.ARMOR_HELD_ITEM;
	static final Option.Bool DURABILITY_COLORS = HudElementOptions.ARMOR_DURABILITY_COLORS;
	static final Option.Bool REVERSED = HudElementOptions.ARMOR_REVERSED;
	private static final HudFrame FRAME = HudFrame.of("hud", "armor", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "armor", 0xFFFFFF);

	private static final int ICON = GuiItems.ICON;
	private static final int ROW = 17;
	private static final int TEXT_GAP = 2;
	private static final int TEXT_OFFSET_Y = 4;
	private static final int SLOT_GAP = 4;
	private static final EquipmentSlot[] ARMOR_SLOTS = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private final List<ItemStack> items = new ArrayList<>(ARMOR_SLOTS.length + 1);
	private final List<String> labels = new ArrayList<>(ARMOR_SLOTS.length + 1);
	/**
	 * Sample items for the editor, made on first use: elements are created while the client starts, before the
	 * item registry is ready.
	 */
	private List<ItemStack> preview;
	private int width;
	private int height;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.addAll(List.of(LAYOUT, DURABILITY, HELD_ITEM, DURABILITY_COLORS, REVERSED));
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
		return "Tu armadura y el objeto en mano, con su durabilidad.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.BOTTOM_RIGHT, -4, -4, 1.0F);
	}

	@Override
	public HudFrame frame() {
		return FRAME;
	}

	@Override
	public List<Setting> generalSettings() {
		return FRAME.settingsWith(STYLE);
	}

	@Override
	public List<Setting> settings() {
		return List.of(
			Setting.of(LAYOUT, "Disposición", layout -> layout == ItemLayout.VERTICAL ? "Vertical" : "Horizontal"),
			Setting.of(DURABILITY, "Durabilidad", Durability::label),
			Setting.of(HELD_ITEM, "Objeto en mano"),
			Setting.of(DURABILITY_COLORS, "Color según desgaste"),
			Setting.of(REVERSED, "Invertir el orden"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		items.clear();
		labels.clear();
		collectItems(minecraft.player, preview);
		if (ClientConfig.get(REVERSED)) {
			Collections.reverse(items);
		}
		Durability durability = ClientConfig.get(DURABILITY);
		Font font = minecraft.font;
		int widest = 0;
		int total = 0;
		for (ItemStack item : items) {
			String label = item.isDamageableItem() ? durability.text(item.getDamageValue(), item.getMaxDamage()) : "";
			labels.add(label);
			int slotWidth = ICON + (label.isEmpty() ? 0 : TEXT_GAP + font.width(label));
			widest = Math.max(widest, slotWidth);
			total += slotWidth + SLOT_GAP;
		}
		if (items.isEmpty()) {
			width = 0;
			height = 0;
		} else if (ClientConfig.get(LAYOUT) == ItemLayout.VERTICAL) {
			width = widest;
			height = items.size() * ROW;
		} else {
			width = total - SLOT_GAP;
			height = ICON;
		}
	}

	private void collectItems(LocalPlayer player, boolean preview) {
		boolean heldItem = ClientConfig.get(HELD_ITEM);
		if (player != null) {
			for (EquipmentSlot slot : ARMOR_SLOTS) {
				addIfPresent(player.getItemBySlot(slot));
			}
			if (heldItem) {
				addIfPresent(player.getMainHandItem());
			}
		}
		if (items.isEmpty() && preview) {
			List<ItemStack> samples = samples();
			int count = heldItem ? samples.size() : ARMOR_SLOTS.length;
			samples.subList(0, count).forEach(this::addIfPresent);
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
		if (!item.isEmpty()) {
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
	public void render(Minecraft minecraft, GuiGraphicsExtractor graphics, boolean alignRight) {
		boolean vertical = ClientConfig.get(LAYOUT) == ItemLayout.VERTICAL;
		boolean colors = ClientConfig.get(DURABILITY_COLORS);
		Font font = minecraft.font;
		int x = 0;
		int y = 0;
		for (int i = 0; i < items.size(); i++) {
			ItemStack item = items.get(i);
			String label = labels.get(i);
			int labelWidth = label.isEmpty() ? 0 : TEXT_GAP + font.width(label);
			int iconX = vertical && alignRight ? width - ICON - labelWidth : x;
			GuiItems.draw(graphics, font, item, iconX, y);
			if (!label.isEmpty()) {
				int color = colors && item.isDamageableItem()
					? Durability.color(item.getDamageValue(), item.getMaxDamage())
					: HudTextStyle.STYLED;
				STYLE.drawText(graphics, font, label, iconX + ICON + TEXT_GAP, y + TEXT_OFFSET_Y, color);
			}
			if (vertical) {
				y += ROW;
			} else {
				x += ICON + labelWidth + SLOT_GAP;
			}
		}
	}
}
