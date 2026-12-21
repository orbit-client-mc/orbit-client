package me.hazch.pvpclient.hud.element;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.hud.fps.FpsLabel;

/**
 * Options of the HUD elements, under {@code "hud"} in {@code pvpclient.json}, declared once for both clients so
 * their keys, defaults and ranges cannot drift apart. Each element registers its own in its {@code options()}.
 */
public final class HudElementOptions {

	// ArmorElement.
	public static final Option.Choice<ItemLayout> ARMOR_LAYOUT =
		Option.choice("hud", "armorLayout", ItemLayout.class, ItemLayout.VERTICAL);
	public static final Option.Choice<Durability> ARMOR_DURABILITY =
		Option.choice("hud", "armorDurability", Durability.class, Durability.REMAINING);
	public static final Option.Bool ARMOR_HELD_ITEM = Option.bool("hud", "armorHeldItem", true);
	public static final Option.Bool ARMOR_DURABILITY_COLORS = Option.bool("hud", "armorDurabilityColors", true);
	public static final Option.Bool ARMOR_REVERSED = Option.bool("hud", "armorReversed", false);

	// ClockElement.
	public static final Option.Choice<ClockText.Format> CLOCK_FORMAT =
		Option.choice("hud", "clockFormat", ClockText.Format.class, ClockText.Format.H24);
	public static final Option.Bool CLOCK_SECONDS = Option.bool("hud", "clockSeconds", false);
	public static final Option.Bool CLOCK_DATE = Option.bool("hud", "clockDate", false);

	// CoordinatesElement.
	public static final Option.Bool COORDINATES_SHOW_DIRECTION = Option.bool("hud", "coordinatesDirection", true);
	public static final Option.Bool COORDINATES_SHOW_BIOME = Option.bool("hud", "coordinatesBiome", true);
	public static final Option.Bool COORDINATES_SHOW_HEIGHT = Option.bool("hud", "coordinatesHeight", true);
	public static final Option.Bool COORDINATES_ONE_LINE = Option.bool("hud", "coordinatesOneLine", false);
	public static final Option.Bool COORDINATES_VALUES_ONLY = Option.bool("hud", "coordinatesValuesOnly", false);

	// EffectsElement.
	public static final Option.Bool EFFECTS_SHOW_ICONS = Option.bool("hud", "effectsIcons", true);
	public static final Option.Bool EFFECTS_SHOW_NAMES = Option.bool("hud", "effectsNames", true);
	public static final Option.Rgb EFFECTS_TIME_COLOR = Option.rgb("hud", "effectsTimeColor", 0xAAAAAA);
	public static final Option.Bool EFFECTS_BLINK = Option.bool("hud", "effectsBlink", false);

	// FpsElement.
	public static final Option.Choice<FpsLabel.Format> FPS_FORMAT =
		Option.choice("hud", "fpsFormat", FpsLabel.Format.class, FpsLabel.Format.SUFFIX);
	public static final Option.Bool FPS_WARNING_COLORS = Option.bool("hud", "fpsWarningColors", false);

	// ItemCounterElement.
	public static final Option.Bool ITEM_COUNTER_GOLDEN_APPLES = Option.bool("hud", "itemCounterGoldenApples", true);
	public static final Option.Bool ITEM_COUNTER_ENDER_PEARLS = Option.bool("hud", "itemCounterEnderPearls", true);
	public static final Option.Bool ITEM_COUNTER_ARROWS = Option.bool("hud", "itemCounterArrows", true);
	public static final Option.Choice<ItemLayout> ITEM_COUNTER_LAYOUT =
		Option.choice("hud", "itemCounterLayout", ItemLayout.class, ItemLayout.VERTICAL);
	public static final Option.Bool ITEM_COUNTER_HIDE_EMPTY = Option.bool("hud", "itemCounterHideEmpty", false);

	// KeystrokesElement.
	public static final Option.Choice<KeyStyle> KEYSTROKES_KEY_STYLE =
		Option.choice("hud", "keystrokesStyle", KeyStyle.class, KeyStyle.FILLED);
	public static final Option.Choice<KeyLabels> KEYSTROKES_LABELS =
		Option.choice("hud", "keystrokesLabels", KeyLabels.class, KeyLabels.LETTERS);
	public static final Option.IntRange KEYSTROKES_KEY_SIZE = Option.intRange("hud", "keystrokesSize", 18, 30, 22);
	public static final Option.Rgb KEYSTROKES_KEY_COLOR = Option.rgb("hud", "keystrokesKeyColor", 0x000000);
	public static final Option.Rgb KEYSTROKES_OUTLINE_COLOR = Option.rgb("hud", "keystrokesOutlineColor", 0xFFFFFF);
	public static final Option.Rgb KEYSTROKES_PRESSED_TEXT_COLOR =
		Option.rgb("hud", "keystrokesPressedTextColor", 0x000000);
	public static final Option.IntRange KEYSTROKES_PRESSED_OPACITY =
		Option.intRange("hud", "keystrokesPressedOpacity", 0, 100, 75);
	public static final Option.IntRange KEYSTROKES_FADE = Option.intRange("hud", "keystrokesFade", 0, 500, 0);
	public static final Option.Bool KEYSTROKES_SHOW_MOUSE = Option.bool("hud", "keystrokesMouse", true);
	public static final Option.Bool KEYSTROKES_SHOW_CPS = Option.bool("hud", "keystrokesCps", true);
	public static final Option.Bool KEYSTROKES_SHOW_SPACE = Option.bool("hud", "keystrokesSpace", true);
	public static final Option.Rgb KEYSTROKES_PRESSED_COLOR = Option.rgb("hud", "keystrokesPressedColor", 0xFFFFFF);
	public static final Option.IntRange KEYSTROKES_OPACITY = Option.intRange("hud", "keystrokesOpacity", 0, 100, 45);
	public static final Option.IntRange KEYSTROKES_KEY_GAP = Option.intRange("hud", "keystrokesGap", 0, 6, 2);

	// MemoryElement.
	public static final Option.Choice<MemoryText.Format> MEMORY_FORMAT =
		Option.choice("hud", "memoryFormat", MemoryText.Format.class, MemoryText.Format.AMOUNT);
	public static final Option.Bool MEMORY_WARNING_COLOR = Option.bool("hud", "memoryWarningColor", false);

	// PotionCounterElement.
	public static final Option.Choice<ItemLayout> POT_COUNTER_LAYOUT =
		Option.choice("hud", "potCounterLayout", ItemLayout.class, ItemLayout.VERTICAL);
	public static final Option.Bool POT_COUNTER_HIDE_EMPTY = Option.bool("hud", "potCounterHideEmpty", false);

	private HudElementOptions() {
	}
}
