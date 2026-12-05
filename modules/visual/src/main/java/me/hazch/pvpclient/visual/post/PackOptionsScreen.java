package me.hazch.pvpclient.visual.post;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import me.hazch.pvpclient.visual.VisualTexts;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.settings.OptionEditor;
import me.hazch.pvpclient.visual.shaderpack.settings.OptionText;
import me.hazch.pvpclient.visual.shaderpack.settings.PackSettings;
import me.hazch.pvpclient.visual.shaderpack.settings.SettingsCell;
import me.hazch.pvpclient.visual.shaderpack.settings.SettingsLayout;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The settings of one shader pack, laid out as the pack's {@code shaders.properties} asks: its screens, profiles and sliders.
 * Left click goes to the next value, right click to the previous, shift-click goes back to the pack's default. Nothing is written
 * until Apply: then the choices are saved next to the pack, and if the pack is the one in use it is read again with them.
 */
public final class PackOptionsScreen extends Screen {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");

	private static final int PREVIOUS = 1;
	private static final int NEXT = 2;
	private static final int RESET = 3;
	private static final int CANCEL = 4;
	private static final int APPLY = 5;
	private static final int BACK = 6;
	private static final int FIRST_CELL = 100;

	private static final int ESCAPE_KEY = 1;
	private static final int RIGHT_BUTTON = 1;
	private static final int MARGIN = 10;
	private static final int TOP = 32;
	/** Room under the list for the page buttons and the three actions. */
	private static final int BOTTOM_RESERVED = 62;
	private static final int ROW_HEIGHT = 22;
	private static final int BUTTON_HEIGHT = 20;
	private static final int GAP = 4;
	private static final int MAX_LIST_WIDTH = 320;
	private static final int MAX_COLUMNS = 2;
	private static final int MIN_CELL_WIDTH = 120;
	private static final int PAGE_BUTTON_WIDTH = 20;
	private static final int BACK_WIDTH = 60;
	private static final int TEXT_PADDING = 8;
	private static final int TOOLTIP_WIDTH = 200;
	private static final int TITLE_Y = 8;
	private static final int STATUS_Y = 20;
	private static final int MAX_PROBLEM = 200;
	private static final int MAX_NAME = 60;

	private static final int WHITE = 0xFFFFFF;
	private static final int GREY = 0xA0A0A0;
	private static final int RED = 0xFF5555;
	private static final int YELLOW = 0xFFFF55;

	private final Screen parent;
	private final String packName;
	private PackSettings initial;
	private PackSettings settings;
	/** Why the pack could not be read, as the error says it; null when it was read. */
	private String loadProblem;
	/** Why the choices could not be saved, as the error says it; null when nothing failed. */
	private String saveProblem;
	/** The sub-screens opened, from the main one; empty on the main screen. */
	private final List<String> path = new ArrayList<>();
	private int page;
	private int pageCount = 1;
	/** A click changed what is shown: the buttons are made again before the next frame (not while the click is being handled). */
	private boolean rebuildPending;
	/** Esc was pressed on the main screen with changes not applied: a second Esc throws them away. */
	private boolean discardArmed;
	private List<SettingsCell> pageCells = List.of();
	private ButtonWidget[] pageButtons = new ButtonWidget[0];
	private int columns = 1;
	private int rows = 1;
	private int cellWidth;
	private int listLeft;
	private int listWidth;

	public PackOptionsScreen(Screen parent, String packName) {
		this.parent = Objects.requireNonNull(parent, "parent");
		this.packName = Objects.requireNonNull(packName, "packName");
	}

	@Override
	public void init() {
		if (initial == null && loadProblem == null) {
			load();
		}
		rebuild();
	}

	private void load() {
		try {
			initial = PackBridge.openSettings(minecraft, packName);
			settings = initial;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read the settings of shader pack '{}'", packName, e);
			loadProblem = describe(e);
		}
	}

	private static String describe(Throwable cause) {
		return PackText.clean(cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage(), MAX_PROBLEM);
	}

	private String currentScreen() {
		return path.isEmpty() ? "" : path.get(path.size() - 1);
	}

	private int perPage() {
		return rows * columns;
	}

	private void measure() {
		listWidth = Math.min(width - MARGIN * 2, MAX_LIST_WIDTH);
		int wanted = settings == null ? 1 : SettingsLayout.columns(currentScreen(), settings.properties());
		columns = Math.max(1, Math.min(MAX_COLUMNS, wanted));
		if (listWidth < columns * MIN_CELL_WIDTH + (columns - 1) * GAP) {
			columns = 1;
		}
		cellWidth = (listWidth - (columns - 1) * GAP) / columns;
		listLeft = width / 2 - listWidth / 2;
		rows = Math.max(1, (height - TOP - BOTTOM_RESERVED) / ROW_HEIGHT);
	}

	private void rebuild() {
		buttons.clear();
		measure();
		List<SettingsCell> cells = settings == null ? List.of() : settings.cells(currentScreen());
		pageCount = Math.max(1, (cells.size() + perPage() - 1) / perPage());
		page = Math.max(0, Math.min(page, pageCount - 1));
		int from = page * perPage();
		pageCells = List.copyOf(cells.subList(from, Math.min(cells.size(), from + perPage())));
		pageButtons = new ButtonWidget[pageCells.size()];
		for (int i = 0; i < pageCells.size(); i++) {
			pageButtons[i] = createButton(i, pageCells.get(i));
			if (pageButtons[i] != null) {
				buttons.add(pageButtons[i]);
			}
		}
		addControls();
	}

	private ButtonWidget createButton(int index, SettingsCell cell) {
		int x = listLeft + (index % columns) * (cellWidth + GAP);
		int y = TOP + (index / columns) * ROW_HEIGHT;
		int id = FIRST_CELL + index;
		return switch (cell) {
			case SettingsCell.Setting setting -> settingButton(id, x, y, setting.option());
			case SettingsCell.Link link -> new ButtonWidget(id, x, y, cellWidth, BUTTON_HEIGHT, fit(screenLabel(link.screen()) + " ..."));
			case SettingsCell.ProfileSelector profile -> new ButtonWidget(id, x, y, cellWidth, BUTTON_HEIGHT,
				fit(VisualTexts.PROFILE.format(settings.profileLabel()
					.orElseGet(VisualTexts.CUSTOM_PROFILE::get))));
			case SettingsCell.Blank blank -> null;
		};
	}

	private ButtonWidget settingButton(int id, int x, int y, ShaderOption option) {
		if (OptionEditor.canSlide(option) && settings.properties().sliders().contains(option.name())) {
			return new SettingSlider(id, x, y, cellWidth, BUTTON_HEIGHT, line(option), option.values().size(),
				OptionEditor.indexOf(option, settings.values()), index -> {
					settings = settings.withValues(OptionEditor.set(option, settings.values(), option.values().get(index)));
					saveProblem = null;
					return line(option);
				});
		}
		ButtonWidget button = new ButtonWidget(id, x, y, cellWidth, BUTTON_HEIGHT, line(option));
		button.active = option.hasChoices();
		return button;
	}

	private String screenLabel(String screen) {
		return SettingsLayout.OTHERS.equals(screen) ? VisualTexts.OTHERS.get()
			: PackText.display(settings.lang().screenLabel(screen), MAX_NAME);
	}

	private String line(ShaderOption option) {
		return fit(OptionText.line(option, settings.values(), settings.lang()));
	}

	private String fit(String text) {
		return textRenderer.trim(text, cellWidth - TEXT_PADDING);
	}

	private void addControls() {
		int actionsY = height - BUTTON_HEIGHT - MARGIN;
		int pagesY = actionsY - BUTTON_HEIGHT - GAP;
		int third = (listWidth - 2 * GAP) / 3;
		ButtonWidget previous = new ButtonWidget(PREVIOUS, listLeft, pagesY, PAGE_BUTTON_WIDTH, BUTTON_HEIGHT, "<");
		ButtonWidget next = new ButtonWidget(NEXT, listLeft + listWidth - PAGE_BUTTON_WIDTH, pagesY, PAGE_BUTTON_WIDTH, BUTTON_HEIGHT, ">");
		previous.visible = pageCount > 1;
		next.visible = pageCount > 1;
		previous.active = page > 0;
		next.active = page < pageCount - 1;
		ButtonWidget back = new ButtonWidget(BACK, MARGIN, TITLE_Y - 2, BACK_WIDTH, BUTTON_HEIGHT,
			"< " + VisualTexts.BACK.get());
		back.visible = !path.isEmpty();
		ButtonWidget reset = new ButtonWidget(RESET, listLeft, actionsY, third, BUTTON_HEIGHT,
			VisualTexts.RESET.get());
		ButtonWidget apply = new ButtonWidget(APPLY, listLeft + 2 * (third + GAP), actionsY, third, BUTTON_HEIGHT,
			VisualTexts.APPLY.get());
		reset.active = settings != null;
		apply.active = settings != null;
		buttons.add(previous);
		buttons.add(next);
		buttons.add(back);
		buttons.add(reset);
		buttons.add(new ButtonWidget(CANCEL, listLeft + third + GAP, actionsY, third, BUTTON_HEIGHT,
			VisualTexts.CANCEL.get()));
		buttons.add(apply);
	}

	@Override
	protected void buttonClicked(ButtonWidget button) {
		if (button.id >= FIRST_CELL) {
			// A slider has already moved itself when it was pressed; only shift-click (back to the default) is left to do.
			if (!(button instanceof SettingSlider) || isShiftDown()) {
				changeCell(button.id - FIRST_CELL, 1, isShiftDown());
			}
			return;
		}
		switch (button.id) {
			case PREVIOUS -> page--;
			case NEXT -> page++;
			case BACK -> goBack();
			case RESET -> {
				settings = settings.withValues(OptionValues.empty());
				saveProblem = null;
			}
			case CANCEL -> {
				minecraft.openScreen(parent);
				return;
			}
			case APPLY -> {
				apply();
				return;
			}
			default -> {
			}
		}
		rebuildPending = true;
	}

	private void goBack() {
		if (!path.isEmpty()) {
			path.remove(path.size() - 1);
			page = 0;
			rebuildPending = true;
		}
	}

	/** {@code direction} positive goes to the next value (or opens a link), negative to the previous; {@code reset} to the default. */
	private void changeCell(int index, int direction, boolean reset) {
		if (index < 0 || index >= pageCells.size()) {
			return;
		}
		switch (pageCells.get(index)) {
			case SettingsCell.Setting setting -> settings = settings.withValues(reset
				? OptionEditor.reset(setting.option(), settings.values())
				: OptionEditor.step(setting.option(), settings.values(), direction));
			case SettingsCell.Link link -> {
				if (direction > 0) {
					path.add(link.screen());
					page = 0;
				}
			}
			case SettingsCell.ProfileSelector profile -> {
				if (!reset) {
					settings = settings.stepProfile(direction);
				}
			}
			case SettingsCell.Blank blank -> {
			}
		}
		saveProblem = null;
		discardArmed = false;
		rebuildPending = true;
	}

	private void apply() {
		if (!settings.differsFrom(initial)) {
			minecraft.openScreen(parent);
			return;
		}
		try {
			PackBridge.saveSettings(minecraft, settings);
			minecraft.openScreen(parent);
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not save the settings of shader pack '{}'", packName, e);
			saveProblem = describe(e);
		}
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		if (button != RIGHT_BUTTON) {
			super.mouseClicked(mouseX, mouseY, button);
			return;
		}
		int cell = cellAt(mouseX, mouseY);
		if (cell >= 0 && pageButtons[cell].active) {
			pageButtons[cell].playClickSound(minecraft.getSoundManager());
			changeCell(cell, -1, false);
		}
	}

	@Override
	protected void mouseReleased(int mouseX, int mouseY, int button) {
		super.mouseReleased(mouseX, mouseY, button);
		// A slider only changes its own text while it is dragged; the rest of the page follows once it is let go.
		rebuildPending = true;
	}

	@Override
	protected void keyPressed(char chr, int key) {
		if (key != ESCAPE_KEY) {
			super.keyPressed(chr, key);
		} else if (!path.isEmpty()) {
			goBack();
		} else if (settings != null && settings.differsFrom(initial) && !discardArmed) {
			discardArmed = true;
		} else {
			minecraft.openScreen(parent);
		}
	}

	private int cellAt(int mouseX, int mouseY) {
		for (int i = 0; i < pageButtons.length; i++) {
			ButtonWidget button = pageButtons[i];
			if (button != null && mouseX >= button.x && mouseX < button.x + cellWidth
				&& mouseY >= button.y && mouseY < button.y + BUTTON_HEIGHT) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		if (rebuildPending) {
			rebuildPending = false;
			rebuild();
		}
		renderBackground();
		drawCenteredString(textRenderer, textRenderer.trim(title(), width - 2 * (BACK_WIDTH + MARGIN)), width / 2, TITLE_Y, WHITE);
		drawStatus();
		super.render(mouseX, mouseY, tickDelta);
		if (pageCount > 1) {
			drawCenteredString(textRenderer, (page + 1) + "/" + pageCount, width / 2, height - BUTTON_HEIGHT * 2 - MARGIN - GAP + 6, GREY);
		}
		drawTooltip(mouseX, mouseY);
	}

	private String title() {
		String name = PackText.display(packName, MAX_NAME);
		StringBuilder title = new StringBuilder(VisualTexts.SETTINGS_TITLE.format(name));
		if (settings != null) {
			path.forEach(screen -> title.append(" > ").append(screenLabel(screen)));
		}
		return title.toString();
	}

	private void drawStatus() {
		int maxWidth = width - MARGIN * 2;
		String problem = loadProblem != null ? VisualTexts.READ_FAILED.format(loadProblem)
			: saveProblem != null ? VisualTexts.SAVE_FAILED.format(saveProblem) : null;
		if (problem != null) {
			drawCenteredString(textRenderer, textRenderer.trim(problem, maxWidth), width / 2, STATUS_Y, RED);
		} else if (discardArmed) {
			drawCenteredString(textRenderer, textRenderer.trim(VisualTexts.DISCARD_ARMED.get(), maxWidth), width / 2,
				STATUS_Y, YELLOW);
		} else if (settings != null && settings.differsFrom(initial)) {
			drawCenteredString(textRenderer, VisualTexts.UNAPPLIED.get(), width / 2, STATUS_Y, YELLOW);
		} else {
			drawCenteredString(textRenderer, textRenderer.trim(VisualTexts.CLICK_HINT.get(), maxWidth),
				width / 2, STATUS_Y, GREY);
		}
		if (settings != null && pageCells.isEmpty()) {
			drawCenteredString(textRenderer, VisualTexts.NO_SETTINGS.get(), width / 2, TOP + ROW_HEIGHT, GREY);
		}
	}

	private void drawTooltip(int mouseX, int mouseY) {
		int cell = cellAt(mouseX, mouseY);
		if (cell < 0) {
			return;
		}
		List<String> lines = tooltipFor(pageCells.get(cell));
		if (!lines.isEmpty()) {
			renderTooltip(lines, mouseX, mouseY);
		}
	}

	private List<String> tooltipFor(SettingsCell cell) {
		List<String> lines = new ArrayList<>();
		switch (cell) {
			case SettingsCell.Setting setting -> {
				OptionText.comment(setting.option(), settings.lang()).ifPresent(text -> lines.addAll(textRenderer.split(text, TOOLTIP_WIDTH)));
				if (!setting.option().hasChoices()) {
					lines.add("§c" + VisualTexts.LOCKED.get());
				}
			}
			case SettingsCell.Link link -> {
				if (SettingsLayout.OTHERS.equals(link.screen())) {
					lines.addAll(textRenderer.split(VisualTexts.OTHERS_TOOLTIP.get(), TOOLTIP_WIDTH));
				} else {
					settings.lang().screenComment(link.screen())
						.ifPresent(text -> lines.addAll(textRenderer.split(PackText.display(text, MAX_PROBLEM), TOOLTIP_WIDTH)));
				}
			}
			case SettingsCell.ProfileSelector profile -> settings.lang().profileComment()
				.ifPresent(text -> lines.addAll(textRenderer.split(PackText.display(text, MAX_PROBLEM), TOOLTIP_WIDTH)));
			case SettingsCell.Blank blank -> {
			}
		}
		return lines;
	}
}
