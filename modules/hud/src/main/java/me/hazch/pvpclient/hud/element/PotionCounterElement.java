package me.hazch.pvpclient.hud.element;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import net.minecraft.entity.living.effect.StatusEffect;
import net.minecraft.entity.living.effect.StatusEffectInstance;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.PotionItem;

/** Splash potions of instant health in the inventory (the "pots" of pot PvP). */
public final class PotionCounterElement extends IconCountElement {

	static final Option.Choice<ArmorElement.Layout> LAYOUT = Option.choice("hud", "potCounterLayout",
		ArmorElement.Layout.class, ArmorElement.Layout.VERTICAL);
	static final Option.Bool HIDE_EMPTY = Option.bool("hud", "potCounterHideEmpty", false);
	private static final HudFrame FRAME = HudFrame.of("hud", "potCounter", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "potCounter", 0xFFFFFF);
	/** Splash potion of healing II, for the icon. */
	private static final int SPLASH_HEALING_II = 16421;
	private static final int MARGIN = 4;
	private static final int DEFAULT_X = -100;

	/** Made on first use: elements exist before the item registry does (see {@link ArmorElement}). */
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
	List<Row> count(PlayerEntity player) {
		int pots = ItemTally.count(player.inventory.items, PotionCounterElement::isHealingSplash, stack -> stack.size);
		return List.of(Row.of(icon(), pots));
	}

	@Override
	List<Row> samples() {
		return List.of(Row.of(icon(), 28));
	}

	private ItemStack icon() {
		if (icon == null) {
			icon = new ItemStack(Items.POTION, 1, SPLASH_HEALING_II);
		}
		return icon;
	}

	private static boolean isHealingSplash(ItemStack stack) {
		if (stack.getItem() != Items.POTION || !PotionItem.isSplashPotion(stack.getMetadata())) {
			return false;
		}
		List<StatusEffectInstance> effects = Items.POTION.getPotionEffects(stack);
		if (effects == null) {
			return false;
		}
		for (StatusEffectInstance effect : effects) {
			if (effect.getId() == StatusEffect.INSTANT_HEALTH.id) {
				return true;
			}
		}
		return false;
	}
}
