package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** How many golden apples, ender pearls and arrows you carry. */
public final class ItemCounterElement extends IconCountElement {

	static final Option.Bool GOLDEN_APPLES = HudElementOptions.ITEM_COUNTER_GOLDEN_APPLES;
	static final Option.Bool ENDER_PEARLS = HudElementOptions.ITEM_COUNTER_ENDER_PEARLS;
	static final Option.Bool ARROWS = HudElementOptions.ITEM_COUNTER_ARROWS;
	static final Option.Choice<ItemLayout> LAYOUT = HudElementOptions.ITEM_COUNTER_LAYOUT;
	static final Option.Bool HIDE_EMPTY = HudElementOptions.ITEM_COUNTER_HIDE_EMPTY;
	private static final HudFrame FRAME = HudFrame.of("hud", "itemCounter", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "itemCounter", 0xFFFFFF);
	private static final int SAMPLE_COUNT = 16;
	private static final int MARGIN = 4;
	private static final int DEFAULT_X = -140;

	/**
	 * One countable kind and the items that count as it; made on first use, after the item registry is ready.
	 * Enchanted golden apples count with golden apples, as on 1.8.9 where both were one item.
	 */
	private record Kind(Option.Bool enabled, ItemStack icon, Item item, Item alsoCounted) {

		Kind(Option.Bool enabled, Item item) {
			this(enabled, new ItemStack(item), item, item);
		}

		boolean matches(ItemStack stack) {
			Item held = stack.getItem();
			return held == item || held == alsoCounted;
		}
	}

	private List<Kind> kinds;

	public ItemCounterElement() {
		super(FRAME, STYLE, LAYOUT, HIDE_EMPTY);
	}

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(List.of(GOLDEN_APPLES, ENDER_PEARLS, ARROWS));
		options.addAll(sharedOptions(FRAME, STYLE, LAYOUT, HIDE_EMPTY));
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "itemCounter";
	}

	@Override
	public String name() {
		return "Contador de objetos";
	}

	@Override
	public String description() {
		return "Manzanas de oro, perlas y flechas que llevas.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.BOTTOM_RIGHT, DEFAULT_X, -MARGIN, 1.0F);
	}

	@Override
	List<Setting> ownSettings() {
		return List.of(
			Setting.of(GOLDEN_APPLES, "Manzanas de oro"),
			Setting.of(ENDER_PEARLS, "Perlas de ender"),
			Setting.of(ARROWS, "Flechas"));
	}

	@Override
	List<Row> count(LocalPlayer player) {
		List<ItemStack> slots = player.getInventory().getNonEquipmentItems();
		List<Row> rows = new ArrayList<>(kinds().size());
		for (Kind kind : kinds()) {
			if (ClientConfig.get(kind.enabled())) {
				rows.add(Row.of(kind.icon(), ItemTally.count(slots, kind::matches, ItemStack::getCount)));
			}
		}
		return rows;
	}

	@Override
	List<Row> samples() {
		return kinds().stream()
			.filter(kind -> ClientConfig.get(kind.enabled()))
			.map(kind -> Row.of(kind.icon(), SAMPLE_COUNT))
			.toList();
	}

	private List<Kind> kinds() {
		if (kinds == null) {
			kinds = List.of(
				new Kind(GOLDEN_APPLES, new ItemStack(Items.GOLDEN_APPLE), Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE),
				new Kind(ENDER_PEARLS, Items.ENDER_PEARL),
				new Kind(ARROWS, Items.ARROW));
		}
		return kinds;
	}
}
