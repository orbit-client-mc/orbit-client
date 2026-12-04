package me.hazch.pvpclient.visual.post;

import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Picks the shader pack: a page of the packs in the {@code shaderpacks} folder (and "none"), apply, read it again, and the reason a
 * pack is not being drawn. Applying reads the pack and meshes the terrain again on the spot, so the game stops for a few seconds.
 */
public final class ShaderPacksScreen extends Screen {

	private static final int PREVIOUS = 1;
	private static final int NEXT = 2;
	private static final int APPLY = 3;
	private static final int RELOAD = 4;
	private static final int DONE = 5;
	private static final int SETTINGS = 6;
	private static final int FIRST_ROW = 100;

	private static final int MIN_ROWS = 3;
	private static final int MAX_ROWS = 8;
	/** Height the title, the page buttons, the actions and three lines of text need besides the rows. */
	private static final int CHROME_HEIGHT = 150;
	private static final int ROW_HEIGHT = 22;
	private static final int BUTTON_HEIGHT = 20;
	private static final int LIST_WIDTH = 240;
	private static final int PAGE_BUTTON_WIDTH = 20;
	private static final int GAP = 4;
	private static final int TEXT_LINE = 12;
	private static final int TEXT_MARGIN = 10;

	private static final int WHITE = 0xFFFFFF;
	private static final int GREY = 0xA0A0A0;
	private static final int GREEN = 0x55FF55;
	private static final int RED = 0xFF5555;
	private static final int YELLOW = 0xFFFF55;

	private static final String NONE_LABEL = "Ninguno";
	private static final String SELECTED_MARK = "§e";

	private final Screen parent;
	private List<String> packs = List.of();
	/** The pack the rows point at, null for none: not applied until Apply. */
	private String selected;
	/** The first {@link #init} takes the chosen pack; later ones (a resize, coming back from the settings) keep what was picked. */
	private boolean selectionKnown;
	private int rowCount = MIN_ROWS;
	private int page;
	private ButtonWidget[] rows = new ButtonWidget[0];
	private ButtonWidget previous;
	private ButtonWidget next;
	private ButtonWidget reload;
	private ButtonWidget settings;

	public ShaderPacksScreen(Screen parent) {
		this.parent = Objects.requireNonNull(parent, "parent");
	}

	@Override
	public void init() {
		packs = PackBridge.availablePacks(minecraft);
		if (!selectionKnown) {
			selected = PackBridge.chosenPack(minecraft);
			selectionKnown = true;
		}
		rowCount = Math.max(MIN_ROWS, Math.min(MAX_ROWS, (height - CHROME_HEIGHT) / ROW_HEIGHT));
		int x = width / 2 - LIST_WIDTH / 2;
		int top = listTop();
		buttons.clear();
		rows = new ButtonWidget[rowCount];
		for (int i = 0; i < rowCount; i++) {
			rows[i] = new ButtonWidget(FIRST_ROW + i, x, top + i * ROW_HEIGHT, LIST_WIDTH, BUTTON_HEIGHT, "");
			buttons.add(rows[i]);
		}
		int pagesY = top + rowCount * ROW_HEIGHT;
		buttons.add(previous = new ButtonWidget(PREVIOUS, x, pagesY, PAGE_BUTTON_WIDTH, BUTTON_HEIGHT, "<"));
		buttons.add(next = new ButtonWidget(NEXT, x + LIST_WIDTH - PAGE_BUTTON_WIDTH, pagesY, PAGE_BUTTON_WIDTH, BUTTON_HEIGHT, ">"));
		int settingsX = x + PAGE_BUTTON_WIDTH + GAP;
		buttons.add(settings = new ButtonWidget(SETTINGS, settingsX, pagesY, LIST_WIDTH - 2 * (PAGE_BUTTON_WIDTH + GAP), BUTTON_HEIGHT,
			"Ajustes del pack..."));
		int actionsY = pagesY + BUTTON_HEIGHT + GAP * 2;
		int third = (LIST_WIDTH - 2 * GAP) / 3;
		buttons.add(new ButtonWidget(APPLY, x, actionsY, third, BUTTON_HEIGHT, "Aplicar"));
		buttons.add(reload = new ButtonWidget(RELOAD, x + third + GAP, actionsY, third, BUTTON_HEIGHT, "Recargar"));
		buttons.add(new ButtonWidget(DONE, x + 2 * (third + GAP), actionsY, third, BUTTON_HEIGHT, "Hecho"));
		refresh();
	}

	private int listTop() {
		return Math.max(TEXT_LINE * 2, height / 2 - (rowCount * ROW_HEIGHT + CHROME_HEIGHT / 2) / 2 - TEXT_LINE);
	}

	/** One more than the packs: the first entry is "none". */
	private int entryCount() {
		return packs.size() + 1;
	}

	private int pageCount() {
		return Math.max(1, (entryCount() + rowCount - 1) / rowCount);
	}

	private String nameAt(int entry) {
		return entry == 0 ? null : packs.get(entry - 1);
	}

	private void refresh() {
		page = Math.max(0, Math.min(page, pageCount() - 1));
		String current = PackBridge.chosenPack(minecraft);
		for (int i = 0; i < rowCount; i++) {
			int entry = page * rowCount + i;
			rows[i].visible = entry < entryCount();
			if (rows[i].visible) {
				String name = nameAt(entry);
				boolean inUse = Objects.equals(name, current) && (name == null || PackBridge.packRunning());
				String label = (name == null ? NONE_LABEL : name) + (inUse ? " (en uso)" : "");
				label = textRenderer.trim(label, LIST_WIDTH - TEXT_MARGIN * 2);
				rows[i].message = Objects.equals(name, selected) ? SELECTED_MARK + "> " + label + " <" : label;
			}
		}
		previous.active = page > 0;
		next.active = page < pageCount() - 1;
		reload.active = current != null;
		settings.active = selected != null;
	}

	@Override
	protected void buttonClicked(ButtonWidget button) {
		if (button.id >= FIRST_ROW && button.id < FIRST_ROW + rowCount) {
			selected = nameAt(page * rowCount + (button.id - FIRST_ROW));
			refresh();
			return;
		}
		switch (button.id) {
			case PREVIOUS -> page--;
			case NEXT -> page++;
			case APPLY -> PackBridge.selectPack(minecraft, selected);
			case RELOAD -> PackBridge.selectPack(minecraft, PackBridge.chosenPack(minecraft));
			case SETTINGS -> {
				minecraft.openScreen(new PackOptionsScreen(this, selected));
				return;
			}
			case DONE -> {
				minecraft.openScreen(parent);
				return;
			}
			default -> {
			}
		}
		packs = PackBridge.availablePacks(minecraft);
		refresh();
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		renderBackground();
		int center = width / 2;
		int top = listTop();
		drawCenteredString(textRenderer, "Shader packs", center, top - TEXT_LINE - 2, WHITE);
		super.render(mouseX, mouseY, tickDelta);
		int y = top + rowCount * ROW_HEIGHT + BUTTON_HEIGHT * 2 + GAP * 3;
		drawStatus(center, y);
	}

	private void drawStatus(int center, int y) {
		String chosen = PackBridge.chosenPack(minecraft);
		String problem = PackBridge.packProblem();
		int maxWidth = width - TEXT_MARGIN * 2;
		if (chosen == null) {
			drawCenteredString(textRenderer, "Sin pack: el juego se dibuja como siempre", center, y, GREY);
		} else if (PackBridge.packRunning()) {
			drawCenteredString(textRenderer, textRenderer.trim("En uso: " + chosen, maxWidth), center, y, GREEN);
		} else if (problem != null) {
			drawCenteredString(textRenderer, textRenderer.trim("No se pudo usar '" + chosen + "'", maxWidth), center, y, RED);
			drawCenteredString(textRenderer, textRenderer.trim(problem, maxWidth), center, y + TEXT_LINE, RED);
		} else {
			drawCenteredString(textRenderer, textRenderer.trim("'" + chosen + "' se carga al entrar en un mundo", maxWidth), center, y, GREY);
		}
		int line = problem != null && chosen != null && !PackBridge.packRunning() ? 2 : 1;
		if (packs.isEmpty()) {
			drawCenteredString(textRenderer, "Pon los packs (.zip o carpeta) en la carpeta shaderpacks", center, y + TEXT_LINE * line, YELLOW);
			line++;
		}
		if (PackBridge.javaOptionPresent()) {
			drawCenteredString(textRenderer, textRenderer.trim("La opcion de Java -Dpvpclient.shaderpack manda al arrancar sobre esta eleccion",
				width - TEXT_MARGIN * 2), center, y + TEXT_LINE * line, YELLOW);
		}
	}
}
