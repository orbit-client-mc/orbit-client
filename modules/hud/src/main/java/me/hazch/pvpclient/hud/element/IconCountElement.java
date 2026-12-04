package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * Rows of "icon and how many you carry". The inventory is counted once per client tick, not every frame; the
 * numbers only change through packets and ticks anyway.
 */
abstract class IconCountElement implements HudElement {

	private static final int ROW = 17;
	private static final int TEXT_GAP = 2;
	private static final int TEXT_OFFSET_Y = 4;

	/** One row: what to draw and how many there are. */
	record Row(ItemStack icon, int count, String label) {

		static Row of(ItemStack icon, int count) {
			return new Row(icon, count, String.valueOf(count));
		}
	}

	private static final int SLOT_GAP = 4;

	private final HudFrame frame;
	private final HudTextStyle style;
	private final Option.Choice<ArmorElement.Layout> layout;
	private final Option.Bool hideEmpty;
	private List<Row> rows = List.of();
	private int countedAtTick = -1;
	private boolean countedForPreview;
	private int width;
	private int height;

	IconCountElement(HudFrame frame, HudTextStyle style, Option.Choice<ArmorElement.Layout> layout,
			Option.Bool hideEmpty) {
		this.frame = frame;
		this.style = style;
		this.layout = layout;
		this.hideEmpty = hideEmpty;
	}

	/** The options every counter declares: its look, how its rows are laid out and whether empty ones show. */
	static List<Option<?>> sharedOptions(HudFrame frame, HudTextStyle style, Option.Choice<ArmorElement.Layout> layout,
			Option.Bool hideEmpty) {
		List<Option<?>> options = new ArrayList<>(frame.options());
		options.addAll(style.options());
		options.add(layout);
		options.add(hideEmpty);
		return List.copyOf(options);
	}

	/** The rows for this inventory; {@code player} is never null. */
	abstract List<Row> count(PlayerEntity player);

	/** Sample rows for the editor outside a world. */
	abstract List<Row> samples();

	/** Settings shown before the ones every counter has. */
	List<Setting> ownSettings() {
		return List.of();
	}

	@Override
	public final HudFrame frame() {
		return frame;
	}

	@Override
	public final List<Setting> generalSettings() {
		return frame.settingsWith(style);
	}

	@Override
	public final List<Setting> settings() {
		List<Setting> settings = new ArrayList<>(ownSettings());
		settings.add(Setting.of(layout, "Disposición",
			value -> value == ArmorElement.Layout.VERTICAL ? "Vertical" : "Horizontal"));
		settings.add(Setting.of(hideEmpty, "Ocultar si no quedan"));
		return List.copyOf(settings);
	}

	@Override
	public final void update(Minecraft minecraft, boolean preview) {
		int tick = minecraft.gui.getTicks();
		// The editor recounts every frame so a setting changed there shows at once.
		if (preview || preview != countedForPreview || tick != countedAtTick) {
			countedAtTick = tick;
			countedForPreview = preview;
			PlayerEntity player = minecraft.player;
			if (player != null) {
				rows = count(player);
			} else {
				rows = preview ? samples() : List.of();
			}
			if (ClientConfig.get(hideEmpty)) {
				rows = rows.stream().filter(row -> row.count() > 0).toList();
			}
		}
		TextRenderer text = minecraft.textRenderer;
		int widest = 0;
		int total = 0;
		for (int i = 0; i < rows.size(); i++) {
			int slot = slotWidth(text, rows.get(i));
			widest = Math.max(widest, slot);
			total += slot + SLOT_GAP;
		}
		if (rows.isEmpty()) {
			width = 0;
			height = 0;
		} else if (ClientConfig.get(layout) == ArmorElement.Layout.VERTICAL) {
			width = widest;
			height = rows.size() * ROW - 1;
		} else {
			width = total - SLOT_GAP;
			height = ROW - 1;
		}
	}

	private static int slotWidth(TextRenderer text, Row row) {
		return GuiItems.ICON + TEXT_GAP + text.getWidth(row.label());
	}

	@Override
	public final int width() {
		return width;
	}

	@Override
	public final int height() {
		return height;
	}

	@Override
	public final void render(Minecraft minecraft, boolean alignRight) {
		TextRenderer text = minecraft.textRenderer;
		ItemRenderer renderer = minecraft.getItemRenderer();
		boolean vertical = ClientConfig.get(layout) == ArmorElement.Layout.VERTICAL;
		int left = 0;
		int y = 0;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			int slot = slotWidth(text, row);
			int x = vertical && alignRight ? width - slot : left;
			GuiItems.draw(renderer, text, row.icon(), x, y);
			style.drawText(text, row.label(), x + GuiItems.ICON + TEXT_GAP, y + TEXT_OFFSET_Y, HudTextStyle.STYLED);
			if (vertical) {
				y += ROW;
			} else {
				left += slot + SLOT_GAP;
			}
		}
	}
}
