package me.hazch.pvpclient.gui.screen;

import java.util.List;
import java.util.OptionalInt;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.lang.KeyNames;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.gui.GameGuiTexts;
import me.hazch.pvpclient.gui.GuiTexts;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.resource.language.I18n;

/**
 * The rows of a settings sheet, one line each with the label on the left and its control on the right: a switch
 * for on/off, a slider for numbers, segments for choices (on a line of their own when they do not fit) and a
 * swatch for colours that opens the palette under it. Changes are saved at once, except option sliders, which
 * save when released (so dragging does not rewrite the config file every frame). A key row shows the key on a
 * button; after pressing it, the screen passes the next key or mouse button here.
 */
final class SettingsForm {

	private static final int ROW = 40;
	private static final int HEADING = 30;
	/** Space above a heading that is not the first row. */
	private static final int SECTION_GAP = 10;
	private static final int STACKED_ROW = 74;
	private static final int PALETTE_ROW = 30;
	private static final int PALETTE_BOTTOM = 6;
	private static final int PALETTE_COLUMNS = 8;
	private static final int SWATCH = 20;
	private static final int SLIDER = 140;
	private static final int NOTE_LINE = 16;
	private static final int NOTE_GAP = 4;
	private static final int NOTE_MAX_LINES = 3;
	private static final int VALUE_COLUMN = 52;
	private static final int LABEL_GAP = 16;
	private static final int VALUE_GAP = 10;
	private static final int SEGMENT_PADDING = 10;
	private static final int SEGMENTS_HEIGHT = 28;
	private static final int SEGMENTS_INSET = 3;
	private static final int KEY_BUTTON = 96;
	private static final int KEY_BUTTON_HEIGHT = 28;
	private static final int KEY_PADDING = 12;
	/** The game's own bindings are named by a translation key; the client's are written as they are shown. */
	private static final String TRANSLATED_PREFIX = "key.";

	private Option.IntRange draggedOption;
	private int draggedValue;
	/** The colour whose palette is open, or null. */
	private Option.Rgb openColor;
	/** The key being chosen, or null. */
	private FeatureKey capturing;
	/** Every binding of the game, to warn about two on the same key. */
	private final Supplier<KeyBinding[]> bindings;

	SettingsForm() {
		this(() -> Minecraft.getInstance().options.keyBindings);
	}

	SettingsForm(Supplier<KeyBinding[]> bindings) {
		this.bindings = bindings;
	}

	boolean isCapturingKey() {
		return capturing != null;
	}

	void cancelCapture() {
		capturing = null;
	}

	/** Takes a key press while a key is being chosen; false when none is. */
	boolean captureKey(char character, int key) {
		if (capturing == null) {
			return false;
		}
		bind(FeatureKeys.captured(character, key, capturing.required()));
		return true;
	}

	/** Takes a mouse button as the new key; false for the one that only cancels, so that its click goes on. */
	boolean captureButton(int button) {
		if (capturing == null) {
			return false;
		}
		OptionalInt code = FeatureKeys.capturedButton(button);
		bind(code);
		return code.isPresent();
	}

	/** The game's binding behind a key; {@link FeatureKey} holds it untyped so the shared code needs no game class. */
	private static KeyBinding gameBinding(FeatureKey key) {
		return (KeyBinding) key.binding().get();
	}

	private void bind(OptionalInt code) {
		KeyBinding binding = gameBinding(capturing);
		capturing = null;
		if (binding != null) {
			code.ifPresent(value -> FeatureKeys.rebind(Minecraft.getInstance(), binding, value));
		}
	}

	/** Every key back to its default. */
	static void resetKeys(List<FeatureKey> keys) {
		for (FeatureKey key : keys) {
			KeyBinding binding = gameBinding(key);
			if (binding != null) {
				FeatureKeys.rebind(Minecraft.getInstance(), binding, binding.getDefaultKeyCode());
			}
		}
	}

	/** Saves a slider value once it is let go; call every frame before painting. */
	void commit(Ui ui) {
		if (draggedOption != null && !ui.isDragging()) {
			ClientConfig.set(draggedOption, draggedValue);
			draggedOption = null;
		}
	}

	void closePalette() {
		openColor = null;
	}

	/** Height in real pixels of the rows at this width. */
	int height(Ui ui, List<SheetRow> rows, int width) {
		int height = 0;
		for (int i = 0; i < rows.size(); i++) {
			height += rowHeight(ui, rows.get(i), i == 0, width);
		}
		return height;
	}

	void paint(Ui ui, String owner, List<SheetRow> rows, int x, int y, int width, int mouseX, int mouseY) {
		int column = valueColumn(ui, rows);
		int top = y;
		for (int i = 0; i < rows.size(); i++) {
			SheetRow row = rows.get(i);
			int height = rowHeight(ui, row, i == 0, width);
			switch (row) {
				case SheetRow.Heading heading -> paintHeading(ui, heading, x, top, height);
				case SheetRow.Note note -> paintNote(ui, note, x, top, width);
				case SheetRow.Slider slider -> paintSlider(ui, slider.label(), slider.value(), slider.fraction(),
					slider.onFraction(), x, top, width, column);
				case SheetRow.Control control -> paintControl(ui, owner, control.setting(), x, top, width, column, mouseX,
					mouseY);
				case SheetRow.KeyBind bind -> paintKey(ui, bind.key(), x, top, width, mouseX, mouseY);
			}
			// No line above a note, which belongs to the row over it, nor at the end of a section.
			boolean isLastOfSection = i + 1 >= rows.size() || rows.get(i + 1) instanceof SheetRow.Heading
				|| rows.get(i + 1) instanceof SheetRow.Note;
			if (!(row instanceof SheetRow.Heading) && !isLastOfSection) {
				ui.renderer().rect(x, top + height - ui.border(), width, ui.border(), Theme.DIVIDER);
			}
			top += height;
		}
	}

	private static void paintNote(Ui ui, SheetRow.Note note, int x, int y, int width) {
		UiFont font = ui.font(Face.REGULAR, 12);
		int lineY = y + ui.px(NOTE_GAP);
		for (String line : noteLines(ui, note, width)) {
			font.draw(ui.renderer(), line, x, lineY, Theme.MUTED_FOREGROUND);
			lineY += ui.px(NOTE_LINE);
		}
	}

	private static List<String> noteLines(Ui ui, SheetRow.Note note, int width) {
		return TextWrap.wrap(note.text(), width, NOTE_MAX_LINES, ui.font(Face.REGULAR, 12)::width);
	}

	/** One width for the values of every slider, so that the tracks line up. */
	private static int valueColumn(Ui ui, List<SheetRow> rows) {
		UiFont mono = ui.font(Face.MONO, 12);
		int column = ui.px(VALUE_COLUMN);
		for (SheetRow row : rows) {
			if (row instanceof SheetRow.Slider slider) {
				column = Math.max(column, mono.width(slider.widest()));
			} else if (row instanceof SheetRow.Control control && control.setting().option() instanceof Option.IntRange range) {
				column = Math.max(column, mono.width(control.setting().displayValue(range.min())));
				column = Math.max(column, mono.width(control.setting().displayValue(range.max())));
			}
		}
		return column;
	}

	/** Every setting back to its default value. */
	static void reset(List<Setting> settings) {
		settings.forEach(setting -> resetOne(setting.option()));
	}

	private static <T> void resetOne(Option<T> option) {
		ClientConfig.set(option, option.defaultValue());
	}

	private int rowHeight(Ui ui, SheetRow row, boolean isFirst, int width) {
		return switch (row) {
			case SheetRow.Heading heading -> ui.px(HEADING + (isFirst ? 0 : SECTION_GAP));
			case SheetRow.Slider slider -> ui.px(ROW);
			case SheetRow.Note note -> noteLines(ui, note, width).size() * ui.px(NOTE_LINE) + 2 * ui.px(NOTE_GAP);
			case SheetRow.Control control -> controlHeight(ui, control.setting(), width);
			case SheetRow.KeyBind bind -> keyHeight(ui, bind.key(), width);
		};
	}

	private int controlHeight(Ui ui, Setting setting, int width) {
		return switch (setting.option()) {
			case Option.Bool bool -> ui.px(ROW);
			case Option.IntRange range -> ui.px(ROW);
			case Option.Choice<?> choice -> choiceHeight(ui, setting, choice, width);
			case Option.Rgb rgb -> ui.px(ROW) + (rgb.equals(openColor) ? paletteHeight(ui, rgb) : 0);
		};
	}

	private void paintControl(Ui ui, String owner, Setting setting, int x, int y, int width, int column, int mouseX,
			int mouseY) {
		switch (setting.option()) {
			case Option.Bool bool -> paintBool(ui, owner, setting.displayLabel(), bool, x, y, width);
			case Option.IntRange range -> paintRange(ui, setting, range, x, y, width, column);
			case Option.Choice<?> choice -> paintChoice(ui, setting, choice, x, y, width, mouseX, mouseY);
			case Option.Rgb rgb -> paintColor(ui, setting.displayLabel(), rgb, x, y, width, mouseX, mouseY);
		}
	}

	private int keyHeight(Ui ui, FeatureKey key, int width) {
		int lines = keyNoteLines(ui, key, width).size();
		return ui.px(ROW) + (lines == 0 ? 0 : lines * ui.px(NOTE_LINE) + ui.px(NOTE_GAP));
	}

	private void paintKey(Ui ui, FeatureKey key, int x, int y, int width, int mouseX, int mouseY) {
		int line = ui.px(ROW);
		label(ui, key.displayLabel(), x, y, line);
		KeyBinding binding = gameBinding(key);
		boolean waiting = key.equals(capturing);
		String text = waiting ? GuiTexts.PRESS_A_KEY.get() : FeatureKeys.name(binding);
		UiFont font = ui.font(Face.MONO, 12);
		int height = ui.px(KEY_BUTTON_HEIGHT);
		int buttonWidth = Math.max(ui.px(KEY_BUTTON), font.width(text) + 2 * ui.px(KEY_PADDING));
		int buttonX = x + width - buttonWidth;
		int buttonY = y + (line - height) / 2;
		boolean hover = Ui.inside(mouseX, mouseY, buttonX, buttonY, buttonWidth, height);
		ui.renderer().roundRect(buttonX, buttonY, buttonWidth, height, ui.px(6), ui.border(),
			waiting ? Theme.RING : hover ? Theme.BORDER_HOVER : Theme.BORDER, hover || waiting ? Theme.SECONDARY : Theme.MUTED);
		font.drawCentered(ui.renderer(), text, buttonX + (buttonWidth - font.width(text)) / 2.0F, buttonY, height,
			Theme.FOREGROUND);
		ui.onClick(buttonX, buttonY, buttonWidth, height, () -> capturing = key);

		UiFont note = ui.font(Face.REGULAR, 12);
		int lineY = y + line;
		for (String part : keyNoteLines(ui, key, width)) {
			note.draw(ui.renderer(), part, x, lineY, waiting ? Theme.MUTED_FOREGROUND : Theme.WARNING);
			lineY += ui.px(NOTE_LINE);
		}
	}

	/** Under a key row: how to leave the capture, or else who else uses its key. Empty when there is nothing to say. */
	private List<String> keyNoteLines(Ui ui, FeatureKey key, int width) {
		String text = keyNote(key);
		return text.isEmpty() ? List.of()
			: TextWrap.wrap(text, width, NOTE_MAX_LINES, ui.font(Face.REGULAR, 12)::width);
	}

	private String keyNote(FeatureKey key) {
		if (key.equals(capturing)) {
			return key.required() ? GuiTexts.KEY_HINT_REQUIRED.get() : GuiTexts.KEY_HINT.get();
		}
		KeyBinding binding = gameBinding(key);
		if (binding == null) {
			return "";
		}
		List<String> others = FeatureKeys.sharing(bindings.get(), binding).stream().map(SettingsForm::bindingName).toList();
		return others.isEmpty() ? ""
			: GameGuiTexts.KEY_CONFLICT.format(String.join(", ", others));
	}

	private static String bindingName(KeyBinding binding) {
		String name = binding.getName();
		String client = KeyNames.display(name);
		String shown = client != null ? client : name.startsWith(TRANSLATED_PREFIX) ? I18n.translate(name) : name;
		return "«" + shown + "»";
	}

	private static void paintHeading(Ui ui, SheetRow.Heading heading, int x, int y, int height) {
		int line = ui.px(HEADING);
		ui.font(Face.SEMIBOLD, 12).drawCentered(ui.renderer(), heading.text(), x, y + height - line, line,
			Theme.MUTED_FOREGROUND);
	}

	private void paintBool(Ui ui, String owner, String label, Option.Bool option, int x, int y, int width) {
		int height = ui.px(ROW);
		label(ui, label, x, y, height);
		int switchWidth = ui.px(36);
		int switchHeight = ui.px(20);
		ui.toggleSwitch(owner + "." + option.path(), ClientConfig.get(option), x + width - switchWidth,
			y + (height - switchHeight) / 2, switchWidth, switchHeight);
		ui.onClick(x, y, width, height, () -> ClientConfig.set(option, !ClientConfig.get(option)));
	}

	private void paintRange(Ui ui, Setting setting, Option.IntRange option, int x, int y, int width, int column) {
		int value = option.equals(draggedOption) ? draggedValue : ClientConfig.get(option);
		paintSlider(ui, setting.displayLabel(), setting.displayValue(value), SettingValues.toFraction(option, value),
			fraction -> {
				draggedOption = option;
				draggedValue = SettingValues.fromFraction(option, fraction);
			}, x, y, width, column);
	}

	private static void paintSlider(Ui ui, String label, String value, double fraction, DoubleConsumer onFraction, int x,
			int y, int width, int column) {
		int height = ui.px(ROW);
		label(ui, label, x, y, height);
		int free = width - ui.font(Face.MEDIUM, 13).width(label) - ui.px(LABEL_GAP) - ui.px(VALUE_GAP) - column;
		int track = Math.min(ui.px(SLIDER), free);
		int trackX = x + width - column - ui.px(VALUE_GAP) - track;
		ui.slider(trackX, y + (height - ui.px(20)) / 2, track, fraction, onFraction);
		valueText(ui, value, x + width, y, height);
	}

	private boolean isStacked(Ui ui, Setting setting, Option.Choice<?> option, int width) {
		int needed = ui.font(Face.MEDIUM, 13).width(setting.displayLabel()) + ui.px(LABEL_GAP) + segmentsWidth(ui,
			setting, option);
		return needed > width;
	}

	private int choiceHeight(Ui ui, Setting setting, Option.Choice<?> option, int width) {
		if (!isStacked(ui, setting, option, width)) {
			return ui.px(ROW);
		}
		int extraRows = grid(ui, setting, option, width).rows() - 1;
		return ui.px(STACKED_ROW) + extraRows * cellHeight(ui);
	}

	private static int cellHeight(Ui ui) {
		return ui.px(SEGMENTS_HEIGHT) - 2 * ui.px(SEGMENTS_INSET);
	}

	/** One row while each segment keeps some room around its name; otherwise equal cells. */
	private static ChoiceGrid grid(Ui ui, Setting setting, Option.Choice<?> option, int width) {
		Object[] values = option.type().getEnumConstants();
		UiFont font = ui.font(Face.MEDIUM, 12);
		int total = 0;
		int widest = 0;
		for (Object value : values) {
			int text = font.width(setting.displayValue(value));
			total += text;
			widest = Math.max(widest, text);
		}
		int inner = width - 2 * ui.px(SEGMENTS_INSET);
		int padding = ui.px(SEGMENT_PADDING);
		return total + values.length * padding <= inner
			? new ChoiceGrid(values.length, 1)
			: ChoiceGrid.of(values.length, widest + padding, inner);
	}

	private static int segmentsWidth(Ui ui, Setting setting, Option.Choice<?> option) {
		UiFont font = ui.font(Face.MEDIUM, 12);
		int total = 2 * ui.px(SEGMENTS_INSET);
		for (Object value : option.type().getEnumConstants()) {
			total += font.width(setting.displayValue(value)) + 2 * ui.px(SEGMENT_PADDING);
		}
		return total;
	}

	private <E extends Enum<E>> void paintChoice(Ui ui, Setting setting, Option.Choice<E> option, int x, int y, int width,
			int mouseX, int mouseY) {
		boolean stacked = isStacked(ui, setting, option, width);
		int line = ui.px(ROW);
		label(ui, setting.displayLabel(), x, y, line);
		E[] values = option.type().getEnumConstants();
		E current = ClientConfig.get(option);
		int inset = ui.px(SEGMENTS_INSET);
		ChoiceGrid grid = stacked ? grid(ui, setting, option, width) : new ChoiceGrid(values.length, 1);
		int height = ui.px(SEGMENTS_HEIGHT) + (grid.rows() - 1) * cellHeight(ui);
		int boxWidth = stacked ? width : segmentsWidth(ui, setting, option);
		int boxX = x + width - boxWidth;
		int boxY = stacked ? y + line - ui.px(2) : y + (line - height) / 2;
		ui.renderer().roundRect(boxX, boxY, boxWidth, height, ui.px(7), Theme.MUTED);
		UiFont font = ui.font(Face.MEDIUM, 12);
		if (grid.rows() > 1) {
			paintCells(ui, setting, option, grid, boxX + inset, boxY + inset, boxWidth - 2 * inset, mouseX, mouseY);
			return;
		}
		int left = boxX + inset;
		// Stacked segments fill the row: each is as wide as its text, plus an equal share of what is left over.
		int spare = width - 2 * inset;
		for (E value : values) {
			spare -= font.width(setting.displayValue(value));
		}
		int padding = stacked ? spare / values.length : 2 * ui.px(SEGMENT_PADDING);
		for (E value : values) {
			int segment = font.width(setting.displayValue(value)) + padding;
			paintSegment(ui, setting, option, value, value == current, left, boxY + inset, segment, mouseX, mouseY);
			left += segment;
		}
	}

	private <E extends Enum<E>> void paintCells(Ui ui, Setting setting, Option.Choice<E> option, ChoiceGrid grid, int x,
			int y, int width, int mouseX, int mouseY) {
		E[] values = option.type().getEnumConstants();
		E current = ClientConfig.get(option);
		int cell = width / grid.columns();
		for (int i = 0; i < values.length; i++) {
			paintSegment(ui, setting, option, values[i], values[i] == current, x + i % grid.columns() * cell,
				y + i / grid.columns() * cellHeight(ui), cell, mouseX, mouseY);
		}
	}

	private <E extends Enum<E>> void paintSegment(Ui ui, Setting setting, Option.Choice<E> option, E value,
			boolean active, int x, int y, int width, int mouseX, int mouseY) {
		int height = cellHeight(ui);
		String text = setting.displayValue(value);
		UiFont font = ui.font(Face.MEDIUM, 12);
		boolean hover = Ui.inside(mouseX, mouseY, x, y, width, height);
		if (active) {
			ui.renderer().roundRect(x, y, width, height, ui.px(5), Theme.SEGMENT_ACTIVE);
		}
		int color = active || hover ? Theme.FOREGROUND : Theme.MUTED_FOREGROUND;
		font.drawCentered(ui.renderer(), text, x + (width - font.width(text)) / 2.0F, y, height, color);
		ui.onClick(x, y, width, height, () -> ClientConfig.set(option, value));
	}

	private static int paletteHeight(Ui ui, Option.Rgb option) {
		int swatches = SettingValues.swatches(ClientConfig.get(option)).size();
		return ui.px((swatches + PALETTE_COLUMNS - 1) / PALETTE_COLUMNS * PALETTE_ROW + PALETTE_BOTTOM);
	}

	private void paintColor(Ui ui, String label, Option.Rgb option, int x, int y, int width, int mouseX, int mouseY) {
		int height = ui.px(ROW);
		int current = ClientConfig.get(option);
		boolean isOpen = option.equals(openColor);
		label(ui, label, x, y, height);
		int size = ui.px(SWATCH);
		int swatchX = x + width - size;
		boolean hover = Ui.inside(mouseX, mouseY, x, y, width, height);
		paintSwatch(ui, current, swatchX, y + (height - size) / 2, size, isOpen ? Theme.RING
			: hover ? Theme.RING : Theme.BORDER_HOVER, isOpen);
		valueText(ui, SettingValues.hex(current), swatchX - ui.px(VALUE_GAP), y, height);
		ui.onClick(x, y, width, height, () -> openColor = isOpen ? null : option);
		if (isOpen) {
			paintPalette(ui, option, current, x, y + height, width, mouseX, mouseY);
		}
	}

	private static void paintPalette(Ui ui, Option.Rgb option, int current, int x, int y, int width, int mouseX,
			int mouseY) {
		List<Integer> swatches = SettingValues.swatches(current);
		int size = ui.px(SWATCH);
		float gap = (width - PALETTE_COLUMNS * size) / (float) (PALETTE_COLUMNS - 1);
		for (int i = 0; i < swatches.size(); i++) {
			int rgb = swatches.get(i);
			int swatchX = Math.round(x + i % PALETTE_COLUMNS * (size + gap));
			int swatchY = y + i / PALETTE_COLUMNS * ui.px(PALETTE_ROW) + ui.px(2);
			boolean selected = rgb == current;
			boolean hover = Ui.inside(mouseX, mouseY, swatchX, swatchY, size, size);
			int ring = selected ? Theme.FOREGROUND : hover ? Theme.RING : Theme.BORDER_HOVER;
			paintSwatch(ui, rgb, swatchX, swatchY, size, ring, selected);
			ui.onClick(swatchX, swatchY, size, size, () -> ClientConfig.set(option, rgb));
		}
	}

	private static void paintSwatch(Ui ui, int rgb, int x, int y, int size, int ring, boolean thick) {
		ui.renderer().roundRect(x, y, size, size, size / 2.0F, ui.border() * (thick ? 2 : 1), ring, 0xFF000000 | rgb);
	}

	private static void label(Ui ui, String text, int x, int y, int height) {
		ui.font(Face.MEDIUM, 13).drawCentered(ui.renderer(), text, x, y, height, Theme.FOREGROUND);
	}

	private static void valueText(Ui ui, String text, int right, int y, int height) {
		UiFont mono = ui.font(Face.MONO, 12);
		mono.drawCentered(ui.renderer(), text, right - mono.width(text), y, height, Theme.MUTED_FOREGROUND);
	}
}
