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
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** How many golden apples, ender pearls and arrows you carry. */
public final class ItemCounterElement extends IconCountElement {

	static final Option.Bool GOLDEN_APPLES = Option.bool("hud", "itemCounterGoldenApples", true);
	static final Option.Bool ENDER_PEARLS = Option.bool("hud", "itemCounterEnderPearls", true);
	static final Option.Bool ARROWS = Option.bool("hud", "itemCounterArrows", true);
	static final Option.Choice<ArmorElement.Layout> LAYOUT = Option.choice("hud", "itemCounterLayout",
		ArmorElement.Layout.class, ArmorElement.Layout.VERTICAL);
	static final Option.Bool HIDE_EMPTY = Option.bool("hud", "itemCounterHideEmpty", false);
	private static final HudFrame FRAME = HudFrame.of("hud", "itemCounter", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "itemCounter", 0xFFFFFF);
	private static final int SAMPLE_COUNT = 16;
	private static final int MARGIN = 4;
	private static final int DEFAULT_X = -140;

	/** One countable item; its icons are made on first use, after the item registry exists. */
	private static final class Kind {

		private final Option.Bool enabled;
		private final Item item;
		/** Enchanted golden apples share the item and differ in damage value; both count. */
		private final ItemStack icon;

		private Kind(Option.Bool enabled, Item item) {
			this.enabled = enabled;
			this.item = item;
			this.icon = new ItemStack(item);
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
	List<Row> count(PlayerEntity player) {
		List<Row> rows = new ArrayList<>(kinds().size());
		for (Kind kind : kinds()) {
			if (ClientConfig.get(kind.enabled)) {
				int total = ItemTally.count(player.inventory.items, stack -> stack.getItem() == kind.item,
					stack -> stack.size);
				rows.add(Row.of(kind.icon, total));
			}
		}
		return rows;
	}

	@Override
	List<Row> samples() {
		return kinds().stream()
			.filter(kind -> ClientConfig.get(kind.enabled))
			.map(kind -> Row.of(kind.icon, SAMPLE_COUNT))
			.toList();
	}

	private List<Kind> kinds() {
		if (kinds == null) {
			kinds = List.of(new Kind(GOLDEN_APPLES, Items.GOLDEN_APPLE), new Kind(ENDER_PEARLS, Items.ENDER_PEARL),
				new Kind(ARROWS, Items.ARROW));
		}
		return kinds;
	}
}
