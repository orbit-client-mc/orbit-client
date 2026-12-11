package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.Collection;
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
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.living.effect.StatusEffect;
import net.minecraft.entity.living.effect.StatusEffectInstance;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.resource.Identifier;

/** Active potion effects with icon, level and time left. Rows are rebuilt every frame only while effects exist. */
public final class EffectsElement implements HudElement {

	static final Option.Bool SHOW_ICONS = Option.bool("hud", "effectsIcons", true);
	static final Option.Bool SHOW_NAMES = Option.bool("hud", "effectsNames", true);
	static final Option.Rgb TIME_COLOR = Option.rgb("hud", "effectsTimeColor", 0xAAAAAA);
	static final Option.Bool BLINK = Option.bool("hud", "effectsBlink", false);
	private static final HudFrame FRAME = HudFrame.of("hud", "effects", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "effects", 0xFFFFFF);

	private static final Identifier INVENTORY = new Identifier("textures/gui/container/inventory.png");
	private static final int ICON = 18;
	private static final int ICONS_PER_ROW = 8;
	private static final int ICON_V = 198;
	private static final int ROW = 20;
	private static final int TEXT_GAP = 3;
	private static final int TICKS_PER_SECOND = 20;
	/** Sample effects for the editor: speed II, strength, fire resistance. */
	private static final List<StatusEffectInstance> PREVIEW = List.of(
		new StatusEffectInstance(1, 90 * TICKS_PER_SECOND, 1),
		new StatusEffectInstance(5, 45 * TICKS_PER_SECOND, 0),
		new StatusEffectInstance(12, 180 * TICKS_PER_SECOND, 0));

	private final GuiElement gui = new GuiElement();
	private final List<Row> rows = new ArrayList<>();
	private int width;
	private int height;

	private record Row(int iconIndex, String name, String time, int ticksLeft) {
	}

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.addAll(List.of(SHOW_ICONS, SHOW_NAMES, TIME_COLOR, BLINK));
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "effects";
	}

	@Override
	public String name() {
		return "Efectos de poción";
	}

	@Override
	public String description() {
		return "Efectos activos con su nivel y el tiempo que les queda.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.MIDDLE_RIGHT, -4, 0, 1.0F);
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
			Setting.of(SHOW_ICONS, "Iconos"),
			Setting.of(SHOW_NAMES, "Nombres"),
			Setting.of(TIME_COLOR, "Color del tiempo"),
			Setting.of(BLINK, "Parpadear al acabarse"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		rows.clear();
		PlayerEntity player = minecraft.player;
		Collection<StatusEffectInstance> active = player == null ? List.of() : player.getStatusEffects();
		if (active.isEmpty() && preview) {
			active = PREVIEW;
		}
		boolean names = ClientConfig.get(SHOW_NAMES);
		boolean icons = ClientConfig.get(SHOW_ICONS);
		TextRenderer text = minecraft.textRenderer;
		int widest = 0;
		for (StatusEffectInstance instance : active) {
			StatusEffect effect = StatusEffect.BY_ID[instance.getId()];
			if (effect == null) {
				continue;
			}
			String name = names ? I18n.translate(effect.getTranslationKey()) + Roman.level(instance.getAmplifier()) : "";
			String time = StatusEffect.getDurationString(instance);
			int iconIndex = icons && effect.hasIcon() ? effect.getIconIndex() : -1;
			Row row = new Row(iconIndex, name, time, instance.getDuration());
			rows.add(row);
			widest = Math.max(widest, rowWidth(text, row, icons));
		}
		width = widest;
		height = rows.size() * ROW;
	}

	private static int rowWidth(TextRenderer text, Row row, boolean icons) {
		int textWidth = Math.max(text.getWidth(row.name()), text.getWidth(row.time()));
		return (icons ? ICON + TEXT_GAP : 0) + textWidth;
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
		TextRenderer text = minecraft.textRenderer;
		boolean icons = ClientConfig.get(SHOW_ICONS);
		int timeColor = ClientConfig.get(TIME_COLOR);
		boolean blink = ClientConfig.get(BLINK);
		long now = System.currentTimeMillis();
		int y = 0;
		for (Row row : rows) {
			int rowTimeColor = blink ? Warnings.ending(row.ticksLeft(), now, timeColor) : timeColor;
			int rowWidth = rowWidth(text, row, icons);
			int x = alignRight ? width - rowWidth : 0;
			if (row.iconIndex() >= 0) {
				drawIcon(minecraft, row.iconIndex(), x, y);
			}
			int textX = icons ? x + ICON + TEXT_GAP : x;
			if (row.name().isEmpty()) {
				STYLE.drawText(text, row.time(), textX, y + 5, rowTimeColor);
			} else {
				STYLE.drawText(text, row.name(), textX, y, HudTextStyle.STYLED);
				STYLE.drawText(text, row.time(), textX, y + HudTextStyle.LINE_HEIGHT, rowTimeColor);
			}
			y += ROW;
		}
	}

	private void drawIcon(Minecraft minecraft, int index, int x, int y) {
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.enableBlend();
		minecraft.getTextureManager().bind(INVENTORY);
		gui.drawTexture(x, y, index % ICONS_PER_ROW * ICON, ICON_V + index / ICONS_PER_ROW * ICON, ICON, ICON);
	}
}
