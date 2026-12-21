package me.hazch.pvpclient.hud.element;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

/** Splash potions of instant health in the inventory (the "pots" of pot PvP). */
public final class PotionCounterElement extends IconCountElement {

	static final Option.Choice<ItemLayout> LAYOUT = HudElementOptions.POT_COUNTER_LAYOUT;
	static final Option.Bool HIDE_EMPTY = HudElementOptions.POT_COUNTER_HIDE_EMPTY;
	private static final HudFrame FRAME = HudFrame.of("hud", "potCounter", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "potCounter", 0xFFFFFF);
	private static final int SAMPLE_COUNT = 28;
	private static final int MARGIN = 4;
	private static final int DEFAULT_X = -100;

	/** Splash potion of healing II, made on first use: elements exist before the item registry is ready. */
	private ItemStack icon;

	public PotionCounterElement() {
		super(FRAME, STYLE, LAYOUT, HIDE_EMPTY);
	}

	public static List<Option<?>> options() {
		return sharedOptions(FRAME, STYLE, LAYOUT, HIDE_EMPTY);
	}

	@Override
	public String id() {
		return "potCounter";
	}

	@Override
	public String name() {
		return "Contador de pociones";
	}

	@Override
	public String description() {
		return "Pociones arrojadizas de curación que te quedan.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.BOTTOM_RIGHT, DEFAULT_X, -MARGIN, 1.0F);
	}

	@Override
	List<Row> count(LocalPlayer player) {
		int pots = ItemTally.count(player.getInventory().getNonEquipmentItems(), PotionCounterElement::isHealingSplash,
			ItemStack::getCount);
		return List.of(Row.of(icon(), pots));
	}

	@Override
	List<Row> samples() {
		return List.of(Row.of(icon(), SAMPLE_COUNT));
	}

	private ItemStack icon() {
		if (icon == null) {
			icon = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_HEALING);
		}
		return icon;
	}

	private static boolean isHealingSplash(ItemStack stack) {
		if (stack.getItem() != Items.SPLASH_POTION) {
			return false;
		}
		PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
		for (MobEffectInstance effect : contents.getAllEffects()) {
			if (effect.is(MobEffects.INSTANT_HEALTH)) {
				return true;
			}
		}
		return false;
	}
}
