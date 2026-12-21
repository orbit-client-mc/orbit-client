package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
import net.minecraft.client.gui.Hud;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;

/**
 * Active potion effects with icon, level and time left. Rows (and their texts) are rebuilt at most once per client
 * tick, since durations only change on ticks; the ending blink is picked per frame from the stored ticks left.
 */
public final class EffectsElement implements HudElement {

	static final Option.Bool SHOW_ICONS = HudElementOptions.EFFECTS_SHOW_ICONS;
	static final Option.Bool SHOW_NAMES = HudElementOptions.EFFECTS_SHOW_NAMES;
	static final Option.Rgb TIME_COLOR = HudElementOptions.EFFECTS_TIME_COLOR;
	static final Option.Bool BLINK = HudElementOptions.EFFECTS_BLINK;
	private static final HudFrame FRAME = HudFrame.of("hud", "effects", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "effects", 0xFFFFFF);

	private static final int ICON = 18;
	private static final int ROW = 20;
	private static final int TEXT_GAP = 3;
	private static final int TIME_ONLY_OFFSET_Y = 5;
	private static final int TICKS_PER_SECOND = 20;
	private static final float NORMAL_TICK_RATE = 20.0F;
	private static final float FULL_DURATION = 1.0F;

	private final List<Row> rows = new ArrayList<>();
	/** Sprite of each effect's icon, so drawing it every frame makes no garbage. */
	private final Map<Holder<MobEffect>, Identifier> sprites = new HashMap<>();
	/** Sample effects for the editor (speed II, strength, fire resistance), made after the registries are ready. */
	private List<MobEffectInstance> preview;
	private int builtAtTick = -1;
	private boolean builtForPreview;
	private boolean builtWithNames;
	private boolean builtWithIcons;
	private int width;
	private int height;

	/** {@code sprite} is null when the icon is hidden; {@code width} is measured once, when the row is built. */
	private record Row(Identifier sprite, String name, String time, int ticksLeft, int width) {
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
		boolean names = ClientConfig.get(SHOW_NAMES);
		boolean icons = ClientConfig.get(SHOW_ICONS);
		int tick = minecraft.gui.hud.getGuiTicks();
		if (tick == builtAtTick && preview == builtForPreview && names == builtWithNames && icons == builtWithIcons) {
			return;
		}
		builtAtTick = tick;
		builtForPreview = preview;
		builtWithNames = names;
		builtWithIcons = icons;
		rebuild(minecraft, preview, names, icons);
	}

	private void rebuild(Minecraft minecraft, boolean preview, boolean names, boolean icons) {
		rows.clear();
		LocalPlayer player = minecraft.player;
		Collection<MobEffectInstance> active = player == null ? List.of() : player.getActiveEffects();
		if (active.isEmpty() && preview) {
			active = samples();
		}
		float tickRate = minecraft.level == null ? NORMAL_TICK_RATE : minecraft.level.tickRateManager().tickrate();
		Font font = minecraft.font;
		int widest = 0;
		for (MobEffectInstance instance : active) {
			Row row = row(font, instance, names, icons, tickRate);
			rows.add(row);
			widest = Math.max(widest, row.width());
		}
		width = widest;
		height = rows.size() * ROW;
	}

	private Row row(Font font, MobEffectInstance instance, boolean names, boolean icons, float tickRate) {
		Holder<MobEffect> effect = instance.getEffect();
		String name = names ? effect.value().getDisplayName().getString() + Roman.level(instance.getAmplifier()) : "";
		String time = MobEffectUtil.formatDuration(instance, FULL_DURATION, tickRate).getString();
		Identifier sprite = icons && instance.showIcon() ? sprites.computeIfAbsent(effect, Hud::getMobEffectSprite) : null;
		// An endless effect never runs out, so it must not blink as if it were about to.
		int ticksLeft = instance.isInfiniteDuration() ? Integer.MAX_VALUE : instance.getDuration();
		return new Row(sprite, name, time, ticksLeft, rowWidth(font, name, time, icons));
	}

	private List<MobEffectInstance> samples() {
		if (preview == null) {
			preview = List.of(
				new MobEffectInstance(MobEffects.SPEED, 90 * TICKS_PER_SECOND, 1),
				new MobEffectInstance(MobEffects.STRENGTH, 45 * TICKS_PER_SECOND, 0),
				new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 180 * TICKS_PER_SECOND, 0));
		}
		return preview;
	}

	private static int rowWidth(Font font, String name, String time, boolean icons) {
		int textWidth = Math.max(font.width(name), font.width(time));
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
	public void render(Minecraft minecraft, GuiGraphicsExtractor graphics, boolean alignRight) {
		Font font = minecraft.font;
		boolean icons = ClientConfig.get(SHOW_ICONS);
		int timeColor = ClientConfig.get(TIME_COLOR);
		boolean blink = ClientConfig.get(BLINK);
		long now = System.currentTimeMillis();
		int y = 0;
		for (Row row : rows) {
			int rowTimeColor = blink ? Warnings.ending(row.ticksLeft(), now, timeColor) : timeColor;
			int x = alignRight ? width - row.width() : 0;
			if (row.sprite() != null) {
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, row.sprite(), x, y, ICON, ICON);
			}
			int textX = icons ? x + ICON + TEXT_GAP : x;
			if (row.name().isEmpty()) {
				STYLE.drawText(graphics, font, row.time(), textX, y + TIME_ONLY_OFFSET_Y, rowTimeColor);
			} else {
				STYLE.drawText(graphics, font, row.name(), textX, y, HudTextStyle.STYLED);
				STYLE.drawText(graphics, font, row.time(), textX, y + HudTextStyle.LINE_HEIGHT, rowTimeColor);
			}
			y += ROW;
		}
	}
}
