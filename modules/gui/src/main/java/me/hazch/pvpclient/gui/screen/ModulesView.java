package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.gui.render.Icon;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;
import me.hazch.pvpclient.gui.render.UiScale;

/**
 * Draws {@link ModulesScreen} (design B, compact): a panel centred over the dimmed game with a header of tabs,
 * "Editar HUD" and search above a grid of cards. A card's sliders button opens its settings dialog. Sizes are
 * design pixels multiplied by {@link UiScale}; a click outside the panel closes it.
 */
final class ModulesView {

	private static final String TITLE = "PvPClient";
	private static final String PLACEHOLDER = "Buscar…";
	private static final String SEARCH_KEY = "Ctrl K";
	private static final String ALL = "Todos";
	private static final String ADVANTAGE = "Ventaja";
	private static final int PANEL_WIDTH = 1000;
	private static final int PANEL_HEIGHT = 620;
	private static final int SCREEN_MARGIN = 24;
	private static final int MAX_COLUMNS = 3;
	private static final int DESCRIPTION_LINES = 2;
	private static final int DIALOG_WIDTH = 340;
	private static final int DIALOG_HEADER = 64;
	private static final int DIALOG_FOOTER = 60;
	private static final int DIALOG_PADDING = 20;
	private static final long CARET_BLINK_MILLIS = 530;

	private record Box(int x, int y, int width, int height) {
		int right() {
			return x + width;
		}

		int bottom() {
			return y + height;
		}
	}

	private final Ui ui = new Ui();
	private final SettingsForm form = new SettingsForm();
	private final Map<String, List<String>> wrapped = new HashMap<>();
	private int wrappedWidth = -1;
	private float maxScroll;
	private float maxSettingsScroll;

	void paint(ModulesScreen screen, int width, int height, int mouseX, int mouseY, boolean buttonDown) {
		ui.drag(mouseX, buttonDown);
		form.commit(ui);
		ui.begin(width, height);

		int margin = ui.px(SCREEN_MARGIN);
		int panelWidth = Math.min(ui.px(PANEL_WIDTH), width - 2 * margin);
		int panelHeight = Math.min(ui.px(PANEL_HEIGHT), height - 2 * margin);
		Box panel = new Box((width - panelWidth) / 2, (height - panelHeight) / 2, panelWidth, panelHeight);
		ui.onClick(0, 0, width, height, screen::close);
		ui.onClick(panel.x(), panel.y(), panel.width(), panel.height(), () -> { });

		ui.renderer().rect(0, 0, width, height, Theme.SCRIM);
		ui.renderer().roundRect(panel.x(), panel.y(), panel.width(), panel.height(), ui.px(14), ui.border(), Theme.BORDER,
			Theme.BACKGROUND);
		int headerHeight = ui.px(60);
		boolean dialogOpen = screen.settingsCard() != null;
		int gridMouseX = dialogOpen ? -1 : mouseX;
		paintGrid(screen, panel, headerHeight, gridMouseX, mouseY);
		paintHeader(screen, panel, headerHeight, gridMouseX, mouseY);
		if (dialogOpen) {
			paintSettings(screen, screen.settingsCard(), panel, mouseX, mouseY);
		}
		ui.end();
	}

	boolean press(int x, int y) {
		return ui.press(x, y);
	}

	float maxScroll() {
		return maxScroll;
	}

	float maxSettingsScroll() {
		return maxSettingsScroll;
	}

	float scrollStep() {
		return ui.px(56);
	}

	// Header: logo, category tabs, "Editar HUD", search.

	private void paintHeader(ModulesScreen screen, Box panel, int headerHeight, int mouseX, int mouseY) {
		int border = ui.border();
		ui.renderer().rect(panel.x() + border, panel.y() + headerHeight - border, panel.width() - 2 * border, border, Theme.BORDER);

		int padding = ui.px(20);
		int logo = ui.px(28);
		int logoX = panel.x() + padding;
		int logoY = panel.y() + (headerHeight - logo) / 2;
		ui.renderer().roundRect(logoX, logoY, logo, logo, ui.px(7), Theme.ACCENT);
		ui.icon(Icon.SWORD, logoX + (logo - ui.px(15)) / 2, logoY + (logo - ui.px(15)) / 2, ui.px(15), Theme.ACCENT_FOREGROUND);
		UiFont title = ui.font(Face.SEMIBOLD, 15);
		int titleX = logoX + logo + ui.px(10);
		title.drawCentered(ui.renderer(), TITLE, titleX, panel.y(), headerHeight, Theme.FOREGROUND);

		int tabsEnd = paintTabs(screen, titleX + title.width(TITLE) + ui.px(20), panel.y(), headerHeight, mouseX, mouseY);
		int buttonHeight = ui.px(34);
		int buttonY = panel.y() + (headerHeight - buttonHeight) / 2;
		int searchWidth = Math.max(ui.px(120), Math.min(ui.px(200), panel.right() - padding - tabsEnd - ui.px(150)));
		int searchX = panel.right() - padding - searchWidth;
		paintSearch(screen, searchX, panel.y(), headerHeight, searchWidth);
		String edit = "Editar HUD";
		int editWidth = ui.buttonWidth(edit, Icon.LAYOUT, false);
		ui.button(edit, Icon.LAYOUT, searchX - ui.px(8) - editWidth, buttonY, buttonHeight, false, true, false, mouseX,
			mouseY, screen::editHud);
	}

	private int paintTabs(ModulesScreen screen, int x, int headerTop, int headerHeight, int mouseX, int mouseY) {
		UiFont label = ui.font(Face.MEDIUM, 13);
		int inset = ui.px(3);
		int tabHeight = ui.px(28);
		int tabPadding = ui.px(10);
		int gap = ui.px(2);
		Map<FeatureCategory, Integer> counts = screen.counts();
		List<FeatureCategory> tabs = new ArrayList<>();
		tabs.add(null);
		tabs.addAll(counts.keySet());

		int total = inset * 2 - gap;
		for (FeatureCategory tab : tabs) {
			total += tabWidth(label, tab, counts, screen.total(), tabPadding) + gap;
		}
		int top = headerTop + (headerHeight - tabHeight - 2 * inset) / 2;
		ui.renderer().roundRect(x, top, total, tabHeight + 2 * inset, ui.px(8), Theme.MUTED);

		int tabX = x + inset;
		for (FeatureCategory tab : tabs) {
			int count = tab == null ? screen.total() : counts.get(tab);
			int tabWidth = tabWidth(label, tab, counts, screen.total(), tabPadding);
			boolean active = tab == screen.category();
			boolean hover = Ui.inside(mouseX, mouseY, tabX, top + inset, tabWidth, tabHeight);
			if (active) {
				ui.renderer().roundRect(tabX, top + inset, tabWidth, tabHeight, ui.px(6), Theme.BACKGROUND);
			}
			String name = CategoryNames.of(tab, ALL);
			int nameColor = active || hover ? Theme.FOREGROUND : Theme.MUTED_FOREGROUND;
			label.drawCentered(ui.renderer(), name, tabX + tabPadding, top + inset, tabHeight, nameColor);
			label.drawCentered(ui.renderer(), " " + count, tabX + tabPadding + label.width(name), top + inset, tabHeight,
				Theme.MUTED_FOREGROUND);
			ui.onClick(tabX, top + inset, tabWidth, tabHeight, () -> screen.selectCategory(tab));
			tabX += tabWidth + gap;
		}
		return x + total;
	}

	private static int tabWidth(UiFont label, FeatureCategory tab, Map<FeatureCategory, Integer> counts, int total, int padding) {
		int count = tab == null ? total : counts.get(tab);
		return label.width(CategoryNames.of(tab, ALL) + " " + count) + 2 * padding;
	}

	private void paintSearch(ModulesScreen screen, int x, int headerTop, int headerHeight, int width) {
		int height = ui.px(34);
		int y = headerTop + (headerHeight - height) / 2;
		boolean focused = screen.searchFocused();
		ui.renderer().roundRect(x, y, width, height, ui.px(6), ui.border(), focused ? Theme.RING : Theme.BORDER, Theme.BACKGROUND);
		int iconSize = ui.px(14);
		ui.icon(Icon.SEARCH, x + ui.px(10), y + (height - iconSize) / 2, iconSize, Theme.MUTED_FOREGROUND);

		UiFont text = ui.font(Face.REGULAR, 13);
		int textX = x + ui.px(30);
		String query = screen.query();
		if (query.isEmpty() && !focused) {
			text.drawCentered(ui.renderer(), PLACEHOLDER, textX, y, height, Theme.MUTED_FOREGROUND);
		} else {
			text.drawCentered(ui.renderer(), query, textX, y, height, Theme.FOREGROUND);
		}
		if (focused && System.currentTimeMillis() / CARET_BLINK_MILLIS % 2 == 0) {
			ui.renderer().rect(textX + text.width(query) + 1, y + ui.px(9), ui.border(), height - ui.px(18), Theme.FOREGROUND);
		}
		if (query.isEmpty()) {
			UiFont mono = ui.font(Face.MONO, 11);
			int keyWidth = mono.width(SEARCH_KEY) + ui.px(10);
			ui.kbd(mono, SEARCH_KEY, x + width - ui.px(7) - keyWidth, y + (height - ui.px(20)) / 2, ui.px(20), keyWidth);
		}
		ui.onClick(x, y, width, height, screen::focusSearch);
	}

	// Grid of cards.

	private void paintGrid(ModulesScreen screen, Box panel, int headerHeight, int mouseX, int mouseY) {
		int border = ui.border();
		int padding = ui.px(20);
		Box viewport = new Box(panel.x() + border, panel.y() + headerHeight, panel.width() - 2 * border,
			panel.height() - headerHeight - border);
		int top = viewport.y() + ui.px(16);
		List<Card> shown = screen.visible();
		CardGrid grid = CardGrid.of(panel.width() - 2 * padding, shown.size(), ui.px(200), ui.px(12), ui.px(156), MAX_COLUMNS);
		maxScroll = Math.max(0, grid.contentHeight() + ui.px(16) - (viewport.bottom() - top));
		if (grid.cardWidth() != wrappedWidth) {
			wrapped.clear();
			wrappedWidth = grid.cardWidth();
		}

		if (shown.isEmpty()) {
			UiFont text = ui.font(Face.REGULAR, 14);
			String message = screen.query().isEmpty() ? "No hay módulos en esta categoría."
				: "Ningún módulo coincide con «" + screen.query() + "».";
			text.draw(ui.renderer(), message, panel.x() + (panel.width() - text.width(message)) / 2.0F, top + ui.px(32),
				Theme.MUTED_FOREGROUND);
			return;
		}

		ui.renderer().clip(viewport.x(), viewport.y(), viewport.width(), viewport.height() - ui.px(4));
		int offset = Math.round(screen.scroll());
		boolean mouseInViewport = mouseY >= viewport.y() && mouseY < viewport.bottom();
		for (int i = 0; i < shown.size(); i++) {
			int x = panel.x() + padding + grid.x(i);
			int y = top + grid.y(i) - offset;
			if (y + grid.cardHeight() < viewport.y() || y > viewport.bottom()) {
				continue;
			}
			paintCard(screen, shown.get(i), new Box(x, y, grid.cardWidth(), grid.cardHeight()), viewport,
				mouseInViewport ? mouseX : -1, mouseY);
		}
		ui.renderer().unclip();
	}

	private void paintCard(ModulesScreen screen, Card card, Box box, Box viewport, int mouseX, int mouseY) {
		int x = box.x();
		int y = box.y();
		int width = box.width();
		boolean hover = Ui.inside(mouseX, mouseY, x, y, width, box.height());
		ui.renderer().roundRect(x, y, width, box.height(), ui.px(10), ui.border(), hover ? Theme.BORDER_HOVER : Theme.BORDER,
			Theme.CARD);

		int padding = ui.px(14);
		int iconBox = ui.px(32);
		int iconSize = ui.px(16);
		ui.renderer().roundRect(x + padding, y + padding, iconBox, iconBox, ui.px(7), ui.border(), Theme.BORDER, Theme.MUTED);
		ui.icon(CategoryNames.icon(card.category()), x + padding + (iconBox - iconSize) / 2,
			y + padding + (iconBox - iconSize) / 2, iconSize, Theme.FOREGROUND_SOFT);

		int hitTop = Math.max(y, viewport.y());
		int hitBottom = Math.min(box.bottom(), viewport.bottom());
		Boolean on = switchState(card);
		if (on != null) {
			int switchWidth = ui.px(36);
			int switchHeight = ui.px(20);
			ui.toggleSwitch(card.key(), on, x + width - padding - switchWidth, y + padding + (iconBox - switchHeight) / 2,
				switchWidth, switchHeight);
			ui.onClick(x, hitTop, width, hitBottom - hitTop, () -> screen.toggle(card));
		} else if (card instanceof Card.FeatureCard featureCard && featureCard.entry().feature() instanceof Feature.Key key) {
			UiFont mono = ui.font(Face.MONO, 11);
			String label = key.keyLabel().get();
			int keyWidth = mono.width(label) + ui.px(14);
			ui.kbd(mono, label, x + width - padding - keyWidth, y + padding + (iconBox - ui.px(22)) / 2, ui.px(22), keyWidth);
		}

		UiFont name = ui.font(Face.SEMIBOLD, 14);
		int nameTop = y + padding + iconBox + ui.px(10);
		name.draw(ui.renderer(), card.name(), x + padding, nameTop, Theme.FOREGROUND);

		UiFont description = ui.font(Face.REGULAR, 12);
		int textWidth = width - 2 * padding;
		List<String> lines = wrapped.computeIfAbsent(card.key(),
			k -> TextWrap.wrap(card.description(), textWidth, DESCRIPTION_LINES, description::width));
		int lineTop = nameTop + name.lineHeight() + ui.px(3);
		for (String line : lines) {
			description.draw(ui.renderer(), line, x + padding, lineTop, Theme.MUTED_FOREGROUND);
			lineTop += ui.px(17);
		}

		int badgeHeight = ui.px(18);
		int badgeY = box.bottom() - padding - badgeHeight;
		int badgeEnd = ui.badge(CategoryNames.of(card.category(), ALL), x + padding, badgeY, badgeHeight,
			Theme.SECONDARY, Theme.SECONDARY, Theme.FOREGROUND_SOFT);
		if (card.advantage()) {
			ui.badge(ADVANTAGE, badgeEnd + ui.px(6), badgeY, badgeHeight, Theme.WARNING_BORDER, Theme.CARD, Theme.WARNING);
		}
		if (!card.settings().isEmpty() && badgeY + badgeHeight > viewport.y() && badgeY < viewport.bottom()) {
			int size = ui.px(30);
			ui.iconButton(Icon.SLIDERS, x + width - ui.px(8) - size, badgeY + (badgeHeight - size) / 2, size, mouseX, mouseY,
				() -> screen.openSettings(card));
		}
	}

	/** The switch of a card, or null when it has none (a key). */
	private static Boolean switchState(Card card) {
		return switch (card) {
			case Card.FeatureCard featureCard -> featureCard.entry().feature() instanceof Feature.Toggle toggle
				? ClientConfig.get(toggle.option()) : null;
			case Card.HudCard hudCard -> ClientHud.placement(hudCard.element()).visible();
		};
	}

	// Settings dialog of one card.

	private void paintSettings(ModulesScreen screen, Card card, Box panel, int mouseX, int mouseY) {
		ui.renderer().roundRect(panel.x(), panel.y(), panel.width(), panel.height(), ui.px(14), Theme.SCRIM);
		ui.onClick(panel.x(), panel.y(), panel.width(), panel.height(), screen::closeSettings);

		int padding = ui.px(DIALOG_PADDING);
		int width = Math.min(ui.px(DIALOG_WIDTH), panel.width() - 2 * padding);
		int content = ui.px(SettingsForm.designHeight(card.settings()));
		int chrome = ui.px(DIALOG_HEADER + DIALOG_FOOTER);
		int height = Math.min(content + chrome + padding, panel.height() - 2 * padding);
		int x = panel.x() + (panel.width() - width) / 2;
		int y = panel.y() + (panel.height() - height) / 2;
		ui.surface(x, y, width, height, ui.px(10));
		ui.onClick(x, y, width, height, () -> { });

		UiFont title = ui.font(Face.SEMIBOLD, 15);
		title.draw(ui.renderer(), card.name(), x + padding, y + ui.px(18), Theme.FOREGROUND);
		ui.font(Face.REGULAR, 12).draw(ui.renderer(), "Ajustes", x + padding, y + ui.px(18) + title.lineHeight() + ui.px(2),
			Theme.MUTED_FOREGROUND);

		int bodyTop = y + ui.px(DIALOG_HEADER);
		int bodyHeight = height - chrome;
		maxSettingsScroll = Math.max(0, content + padding / 2.0F - bodyHeight);
		int offset = Math.round(Math.min(screen.settingsScroll(), maxSettingsScroll));
		ui.renderer().clip(x, bodyTop, width, bodyHeight);
		boolean mouseInBody = mouseY >= bodyTop && mouseY < bodyTop + bodyHeight;
		form.paint(ui, card.key(), card.settings(), x + padding, bodyTop - offset, width - 2 * padding,
			mouseInBody ? mouseX : -1, mouseY);
		ui.renderer().unclip();

		int footerTop = y + height - ui.px(DIALOG_FOOTER);
		// Rows scrolled under the header or footer must not take their clicks.
		ui.onClick(x, y, width, bodyTop - y, () -> { });
		ui.onClick(x, footerTop, width, y + height - footerTop, () -> { });
		int close = ui.px(28);
		ui.iconButton(Icon.CLOSE, x + width - ui.px(12) - close, y + ui.px(12), close, mouseX, mouseY, screen::closeSettings);
		ui.renderer().rect(x + ui.border(), footerTop, width - 2 * ui.border(), ui.border(), Theme.BORDER);
		int buttonHeight = ui.px(32);
		int buttonY = footerTop + (ui.px(DIALOG_FOOTER) - buttonHeight) / 2;
		int left = x + padding;
		left += ui.button("Restablecer", Icon.RESET, left, buttonY, buttonHeight, false, false, false, mouseX, mouseY,
			() -> SettingsForm.reset(card.settings()));
		if (card instanceof Card.HudCard hudCard) {
			ui.button("Mover", Icon.LAYOUT, left + ui.px(4), buttonY, buttonHeight, false, false, false, mouseX, mouseY,
				() -> screen.editHud(hudCard.element().key()));
		}
		int doneWidth = ui.buttonWidth("Listo", null, true);
		ui.button("Listo", null, x + width - padding - doneWidth, buttonY, buttonHeight, true, false, false, mouseX, mouseY,
			screen::closeSettings);
	}
}
