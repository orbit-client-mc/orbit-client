package me.hazch.pvpclient.gui.screen;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;

/**
 * Rows that edit a list of {@link Setting}s: a switch for on/off, a slider for numbers, segments for choices and
 * swatches for colours. Changes are saved at once, except sliders, which save when released (so dragging does
 * not rewrite the config file every frame).
 */
final class SettingsForm {

	private static final int BOOL_ROW = 30;
	private static final int SLIDER_ROW = 50;
	private static final int CHOICE_ROW = 60;
	private static final int COLOR_ROW = 52;
	private static final int ROW_GAP = 8;

	private Option.IntRange draggedOption;
	private int draggedValue;

	/** Height in design pixels of the rows for these settings. */
	static int designHeight(List<Setting> settings) {
		int height = 0;
		for (Setting setting : settings) {
			height += rowHeight(setting.option()) + ROW_GAP;
		}
		return Math.max(0, height - ROW_GAP);
	}

	private static int rowHeight(Option<?> option) {
		return switch (option) {
			case Option.Bool bool -> BOOL_ROW;
			case Option.IntRange range -> SLIDER_ROW;
			case Option.Choice<?> choice -> CHOICE_ROW;
			case Option.Rgb rgb -> COLOR_ROW;
		};
	}

	/** Saves a slider value once it is let go; call every frame before painting. */
	void commit(Ui ui) {
		if (draggedOption != null && !ui.isDragging()) {
			ClientConfig.set(draggedOption, draggedValue);
			draggedOption = null;
		}
	}

	void paint(Ui ui, String owner, List<Setting> settings, int x, int y, int width, int mouseX, int mouseY) {
		int top = y;
		for (Setting setting : settings) {
			Option<?> option = setting.option();
			switch (option) {
				case Option.Bool bool -> paintBool(ui, owner, setting, bool, x, top, width, mouseX, mouseY);
				case Option.IntRange range -> paintSlider(ui, setting, range, x, top, width);
				case Option.Choice<?> choice -> paintChoice(ui, setting, choice, x, top, width, mouseX, mouseY);
				case Option.Rgb rgb -> paintColor(ui, setting, rgb, x, top, width, mouseX, mouseY);
			}
			top += ui.px(rowHeight(option) + ROW_GAP);
		}
	}

	/** Every setting back to its default value. */
	static void reset(List<Setting> settings) {
		settings.forEach(setting -> resetOne(setting.option()));
	}

	private static <T> void resetOne(Option<T> option) {
		ClientConfig.set(option, option.defaultValue());
	}

	private void paintBool(Ui ui, String owner, Setting setting, Option.Bool option, int x, int y, int width, int mouseX,
			int mouseY) {
		int height = ui.px(BOOL_ROW);
		label(ui, setting.label(), x, y, height);
		int switchWidth = ui.px(36);
		int switchHeight = ui.px(20);
		ui.toggleSwitch(owner + "." + option.path(), ClientConfig.get(option), x + width - switchWidth,
			y + (height - switchHeight) / 2, switchWidth, switchHeight);
		ui.onClick(x, y, width, height, () -> ClientConfig.set(option, !ClientConfig.get(option)));
	}

	private void paintSlider(Ui ui, Setting setting, Option.IntRange option, int x, int y, int width) {
		int value = option == draggedOption ? draggedValue : ClientConfig.get(option);
		int labelHeight = ui.px(22);
		label(ui, setting.label(), x, y, labelHeight);
		valueText(ui, setting.valueText().apply(value), x + width, y, labelHeight);
		ui.slider(x + ui.px(8), y + ui.px(26), width - ui.px(16), SettingValues.toFraction(option, value), fraction -> {
			draggedOption = option;
			draggedValue = SettingValues.fromFraction(option, fraction);
		});
	}

	private <E extends Enum<E>> void paintChoice(Ui ui, Setting setting, Option.Choice<E> option, int x, int y, int width,
			int mouseX, int mouseY) {
		int labelHeight = ui.px(22);
		label(ui, setting.label(), x, y, labelHeight);
		E[] values = option.type().getEnumConstants();
		E current = ClientConfig.get(option);
		int inset = ui.px(3);
		int top = y + ui.px(26);
		int height = ui.px(34);
		ui.renderer().roundRect(x, top, width, height, ui.px(8), Theme.MUTED);
		int segment = (width - 2 * inset) / values.length;
		UiFont font = ui.font(Face.MEDIUM, 12);
		for (int i = 0; i < values.length; i++) {
			E value = values[i];
			int segmentX = x + inset + i * segment;
			boolean active = value == current;
			boolean hover = Ui.inside(mouseX, mouseY, segmentX, top + inset, segment, height - 2 * inset);
			if (active) {
				ui.renderer().roundRect(segmentX, top + inset, segment, height - 2 * inset, ui.px(6), Theme.BACKGROUND);
			}
			String text = setting.valueText().apply(value);
			int color = active || hover ? Theme.FOREGROUND : Theme.MUTED_FOREGROUND;
			font.drawCentered(ui.renderer(), text, segmentX + (segment - font.width(text)) / 2.0F, top + inset,
				height - 2 * inset, color);
			ui.onClick(segmentX, top + inset, segment, height - 2 * inset, () -> ClientConfig.set(option, value));
		}
	}

	private void paintColor(Ui ui, Setting setting, Option.Rgb option, int x, int y, int width, int mouseX, int mouseY) {
		int labelHeight = ui.px(22);
		int current = ClientConfig.get(option);
		label(ui, setting.label(), x, y, labelHeight);
		valueText(ui, SettingValues.hex(current), x + width, y, labelHeight);
		List<Integer> swatches = SettingValues.swatches(current);
		int size = ui.px(20);
		int gap = Math.max(ui.px(4), (width - swatches.size() * size) / Math.max(1, swatches.size() - 1));
		int top = y + ui.px(28);
		for (int i = 0; i < swatches.size(); i++) {
			int rgb = swatches.get(i);
			int swatchX = x + i * (size + gap);
			boolean selected = rgb == current;
			boolean hover = Ui.inside(mouseX, mouseY, swatchX, top, size, size);
			int ring = selected ? Theme.RING : hover ? Theme.BORDER_HOVER : Theme.BORDER;
			ui.renderer().roundRect(swatchX, top, size, size, size / 2.0F, ui.border() * (selected ? 2 : 1), ring,
				0xFF000000 | rgb);
			ui.onClick(swatchX, top, size, size, () -> ClientConfig.set(option, rgb));
		}
	}

	private static void label(Ui ui, String text, int x, int y, int height) {
		ui.font(Face.MEDIUM, 13).drawCentered(ui.renderer(), text, x, y, height, Theme.FOREGROUND);
	}

	private static void valueText(Ui ui, String text, int right, int y, int height) {
		UiFont mono = ui.font(Face.MONO, 12);
		mono.drawCentered(ui.renderer(), text, right - mono.width(text), y, height, Theme.MUTED_FOREGROUND);
	}
}
