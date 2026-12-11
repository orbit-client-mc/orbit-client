package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.font.FontCatalog;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.gui.GameGuiTexts;
import me.hazch.pvpclient.gui.GuiTexts;
import me.hazch.pvpclient.gui.render.Icon;
import me.hazch.pvpclient.gui.render.OrbitMark;
import me.hazch.pvpclient.gui.render.Textures;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;
import me.hazch.pvpclient.gui.render.UiScale;

/**
 * Draws {@link ModulesScreen} (design B, compact): a panel centred over the dimmed game with a header of tabs, the
 * active profile, "Editar HUD" and search above a grid of cards. A card's sliders button opens its settings dialog. Sizes are
 * design pixels multiplied by {@link UiScale}; a click outside the panel closes it.
 */
final class ModulesView {

	private static final String TITLE = "orbit";
	private static final String SEARCH_KEY = "Ctrl K";
	private static final int PANEL_WIDTH = 1000;
	private static final int PANEL_HEIGHT = 620;
	private static final int SCREEN_MARGIN = 24;
	private static final int MAX_COLUMNS = 3;
	private static final int DESCRIPTION_LINES = 2;
	private static final int SHEET_WIDTH = 440;
	/** How much of the panel stays visible beside the sheet, at least. */
	private static final int SHEET_MARGIN = 48;
	private static final long CARET_BLINK_MILLIS = 530;
	private static final int PROFILE_NAME_WIDTH = 96;
	private static final int MIN_SEARCH_WIDTH = 96;
	private static final int MAX_SEARCH_WIDTH = 200;
	/** Narrower than this, the search box has no room for its shortcut. */
	private static final int SEARCH_KEY_MIN_WIDTH = 160;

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
	private float maxProfilesScroll;
	private String sheetKey;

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
		boolean dialogOpen = screen.settingsCard() != null || screen.profiles() != null || screen.fonts() != null;
		int gridMouseX = dialogOpen ? -1 : mouseX;
		paintGrid(screen, panel, headerHeight, gridMouseX, mouseY);
		paintHeader(screen, panel, headerHeight, gridMouseX, mouseY);
		if (screen.profiles() != null) {
			paintProfiles(screen, panel, mouseX, mouseY);
		} else if (screen.settingsCard() != null) {
			paintSettings(screen, screen.settingsCard(), panel, screen.fonts() == null ? mouseX : -1, mouseY);
			if (screen.fonts() != null) {
				paintFonts(screen, panel, mouseX, mouseY);
			}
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

	float maxProfilesScroll() {
		return maxProfilesScroll;
	}

	float scrollStep() {
		return ui.px(56);
	}

	/** The settings sheet's key capture (see {@link SettingsForm}). */
	boolean isCapturingKey() {
		return form.isCapturingKey();
	}

	boolean captureKey(char character, int key) {
		return form.captureKey(character, key);
	}

	boolean captureButton(int button) {
		return form.captureButton(button);
	}

	void cancelCapture() {
		form.cancelCapture();
	}

	// Header: logo, category tabs, profile, "Editar HUD", search.

	private void paintHeader(ModulesScreen screen, Box panel, int headerHeight, int mouseX, int mouseY) {
		int border = ui.border();
		ui.renderer().rect(panel.x() + border, panel.y() + headerHeight - border, panel.width() - 2 * border, border, Theme.BORDER);

		int padding = ui.px(20);
		int logo = ui.px(22);
		int logoX = panel.x() + padding;
		int logoY = panel.y() + (headerHeight - logo) / 2;
		ui.renderer().image(Textures.orbitMark(OrbitMark.RING, logo), logoX, logoY, logo, logo, Theme.FOREGROUND);
		ui.renderer().image(Textures.orbitMark(OrbitMark.MOON, logo), logoX, logoY, logo, logo, Theme.BRAND_MOON);
		UiFont title = ui.font(Face.SEMIBOLD, 15);
		int titleX = logoX + logo + ui.px(10);
		title.drawCentered(ui.renderer(), TITLE, titleX, panel.y(), headerHeight, Theme.FOREGROUND);

		int tabsEnd = paintTabs(screen, titleX + title.width(TITLE) + ui.px(20), panel.y(), headerHeight, mouseX, mouseY);
		int buttonHeight = ui.px(34);
		int buttonY = panel.y() + (headerHeight - buttonHeight) / 2;
		paintHeaderActions(screen, panel.right() - padding, tabsEnd + ui.px(12), panel.y(), headerHeight, buttonY,
			buttonHeight, mouseX, mouseY);
	}

	/**
	 * The profile and "Editar HUD" buttons and the search box, ending at {@code right}. On a narrow window "Editar
	 * HUD" drops its label first, and then the profile its name, so that they never cover the tabs.
	 */
	private void paintHeaderActions(ModulesScreen screen, int right, int left, int headerTop, int headerHeight, int y,
			int height, int mouseX, int mouseY) {
		int gap = ui.px(8);
		String profile = profileLabel(screen);
		String edit = GuiTexts.EDIT_HUD.get();
		int room = right - left - ui.px(MIN_SEARCH_WIDTH);
		if (actionsWidth(profile, edit, gap) > room) {
			edit = "";
		}
		if (profile != null && actionsWidth(profile, edit, gap) > room) {
			profile = "";
		}
		int free = right - left - actionsWidth(profile, edit, gap);
		int searchWidth = Math.max(ui.px(MIN_SEARCH_WIDTH), Math.min(ui.px(MAX_SEARCH_WIDTH), free));
		int searchX = right - searchWidth;
		paintSearch(screen, searchX, headerTop, headerHeight, searchWidth);
		int editX = searchX - gap - ui.buttonWidth(edit, Icon.LAYOUT, false);
		ui.button(edit, Icon.LAYOUT, editX, y, height, false, true, false, mouseX, mouseY, screen::editHud);
		if (profile != null) {
			ui.button(profile, Icon.LAYERS, editX - gap - ui.buttonWidth(profile, Icon.LAYERS, false), y, height, false,
				true, screen.profiles() != null, mouseX, mouseY, screen::openProfiles);
		}
	}

	/** What the buttons take, each with the gap after it. */
	private int actionsWidth(String profile, String edit, int gap) {
		int width = ui.buttonWidth(edit, Icon.LAYOUT, false) + gap;
		return profile == null ? width : width + ui.buttonWidth(profile, Icon.LAYERS, false) + gap;
	}

	/** The active profile's name, cut to what its button may take; null without profiles. */
	private String profileLabel(ModulesScreen screen) {
		String name = screen.activeProfile();
		if (name == null) {
			return null;
		}
		UiFont font = ui.font(Face.MEDIUM, 13);
		return TextWrap.wrap(name, ui.px(PROFILE_NAME_WIDTH), 1, font::width).get(0);
	}

	/** The profiles sheet, over the right of the panel like a card's settings. */
	private void paintProfiles(ModulesScreen screen, Box panel, int mouseX, int mouseY) {
		ui.renderer().roundRect(panel.x(), panel.y(), panel.width(), panel.height(), ui.px(14), Theme.SCRIM);
		ui.onClick(panel.x(), panel.y(), panel.width(), panel.height(), screen::closeProfiles);
		int width = Math.min(ui.px(SHEET_WIDTH), panel.width() - ui.px(SHEET_MARGIN));
		maxProfilesScroll = ProfilesSheet.paint(ui, screen.profiles(),
			new SettingsSheet.Bounds(panel.right() - width, panel.y(), width, panel.height()), screen.profilesScroll(),
			screen::closeProfiles, mouseX, mouseY);
	}

	/** The font browser, over the settings sheet of the font card. */
	private void paintFonts(ModulesScreen screen, Box panel, int mouseX, int mouseY) {
		ui.renderer().roundRect(panel.x(), panel.y(), panel.width(), panel.height(), ui.px(14), Theme.SCRIM);
		ui.onClick(panel.x(), panel.y(), panel.width(), panel.height(), screen::closeFonts);
		int width = Math.min(ui.px(SHEET_WIDTH), panel.width() - ui.px(SHEET_MARGIN));
		FontsSheet.paint(ui, screen.fonts(), new SettingsSheet.Bounds(panel.right() - width, panel.y(), width, panel.height()),
			screen::closeFonts, mouseX, mouseY);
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
			String name = CategoryNames.of(tab, GuiTexts.ALL.get());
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
		return label.width(CategoryNames.of(tab, GuiTexts.ALL.get()) + " " + count) + 2 * padding;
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
			text.drawCentered(ui.renderer(), GuiTexts.SEARCH.get(), textX, y, height, Theme.MUTED_FOREGROUND);
		} else {
			text.drawCentered(ui.renderer(), query, textX, y, height, Theme.FOREGROUND);
		}
		if (focused && System.currentTimeMillis() / CARET_BLINK_MILLIS % 2 == 0) {
			ui.renderer().rect(textX + text.width(query) + 1, y + ui.px(9), ui.border(), height - ui.px(18), Theme.FOREGROUND);
		}
		if (query.isEmpty() && width >= ui.px(SEARCH_KEY_MIN_WIDTH)) {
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
			String message = screen.query().isEmpty() ? GuiTexts.EMPTY_CATEGORY.get()
				: GuiTexts.NO_MATCH.format(screen.query());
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
		if (on == null && card.isConfigurable()) {
			// A card without a switch opens its panel, where its key is changed.
			ui.onClick(x, hitTop, width, hitBottom - hitTop, () -> screen.openSettings(card));
		}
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
		// Keyed by the text, not the card: it changes with the game's language or when new texts are downloaded.
		String text = card.description();
		List<String> lines = wrapped.computeIfAbsent(text,
			k -> TextWrap.wrap(text, textWidth, DESCRIPTION_LINES, description::width));
		int lineTop = nameTop + name.lineHeight() + ui.px(3);
		for (String line : lines) {
			description.draw(ui.renderer(), line, x + padding, lineTop, Theme.MUTED_FOREGROUND);
			lineTop += ui.px(17);
		}

		int badgeHeight = ui.px(18);
		int badgeY = box.bottom() - padding - badgeHeight;
		int badgeEnd = ui.badge(CategoryNames.of(card.category(), GuiTexts.ALL.get()), x + padding, badgeY, badgeHeight,
			Theme.SECONDARY, Theme.SECONDARY, Theme.FOREGROUND_SOFT);
		if (card.advantage()) {
			ui.badge(GuiTexts.ADVANTAGE.get(), badgeEnd + ui.px(6), badgeY, badgeHeight, Theme.WARNING_BORDER,
				Theme.CARD, Theme.WARNING);
		}
		if (card.isConfigurable() && badgeY + badgeHeight > viewport.y() && badgeY < viewport.bottom()) {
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

	/** A sheet over the right of the panel; a click on the dimmed rest closes it. */
	private void paintSettings(ModulesScreen screen, Card card, Box panel, int mouseX, int mouseY) {
		ui.renderer().roundRect(panel.x(), panel.y(), panel.width(), panel.height(), ui.px(14), Theme.SCRIM);
		ui.onClick(panel.x(), panel.y(), panel.width(), panel.height(), screen::closeSettings);
		if (!card.key().equals(sheetKey)) {
			sheetKey = card.key();
			form.closePalette();
			form.cancelCapture();
		}

		int width = Math.min(ui.px(SHEET_WIDTH), panel.width() - ui.px(SHEET_MARGIN));
		SettingsSheet.Header header = new SettingsSheet.Header(card.name(), card.description(), toggleOf(screen, card),
			screen::closeSettings);
		List<SettingsSheet.Action> trailing = new ArrayList<>(2);
		List<SheetRow> rows;
		Runnable reset;
		if (card instanceof Card.HudCard hudCard) {
			rows = ElementSettings.rows(hudCard.element());
			reset = () -> ElementSettings.resetLook(hudCard.element());
			trailing.add(new SettingsSheet.Action(GuiTexts.MOVE_IN_HUD.get(), Icon.LAYOUT, false,
				() -> screen.editHud(hudCard.element().key())));
		} else {
			rows = SheetRow.forFeature(card.settings(), card.keys());
			reset = () -> {
				SettingsForm.reset(card.settings());
				SettingsForm.resetKeys(card.keys());
			};
		}
		trailing.add(new SettingsSheet.Action(GuiTexts.DONE.get(), null, true, screen::closeSettings));
		List<SettingsSheet.Action> leading = new ArrayList<>(2);
		leading.add(new SettingsSheet.Action(GuiTexts.RESET.get(), Icon.RESET, false, reset));
		if (card.key().equals(FontCatalog.FEATURE_KEY) && screen.canBrowseFonts()) {
			leading.add(new SettingsSheet.Action(GameGuiTexts.BROWSE_FONTS.get(), Icon.SEARCH, false, screen::openFonts));
		}
		maxSettingsScroll = SettingsSheet.paint(ui, form, card.key(), header, rows, leading, trailing,
			new SettingsSheet.Bounds(panel.right() - width, panel.y(), width, panel.height()), screen.settingsScroll(),
			mouseX, mouseY);
	}

	/** The sheet's switch: the feature's, or whether the element shows. Keys have none. */
	private static SettingsSheet.Toggle toggleOf(ModulesScreen screen, Card card) {
		return switch (card) {
			case Card.FeatureCard featureCard -> featureCard.entry().feature() instanceof Feature.Toggle toggle
				? new SettingsSheet.Toggle(ClientConfig.get(toggle.option()), () -> screen.toggle(card))
				: null;
			case Card.HudCard hudCard -> new SettingsSheet.Toggle(ClientHud.placement(hudCard.element()).visible(),
				() -> screen.toggle(card));
		};
	}
}
