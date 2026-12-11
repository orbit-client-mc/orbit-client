package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import me.hazch.pvpclient.core.font.FontBrowser;
import me.hazch.pvpclient.core.font.FontCatalog;
import me.hazch.pvpclient.core.font.FontCatalog.Entry;
import me.hazch.pvpclient.core.font.FontCatalog.Status;
import me.hazch.pvpclient.core.font.FontListing;
import me.hazch.pvpclient.gui.GameGuiTexts;
import me.hazch.pvpclient.gui.GuiTexts;
import me.hazch.pvpclient.gui.render.Icon;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;

/**
 * Draws a {@link FontBrowser} as a sheet at the side of the module screen: a search box, the category filters, a page
 * of fonts each with its button to install or use it, and the page controls at the foot. How many rows a page has
 * follows the height of the sheet. What the catalog says is cut to the width of its row.
 */
final class FontsSheet {

	private static final int PADDING = 20;
	private static final int HEADER_TOP = 16;
	private static final int CLOSE = 28;
	private static final int FIELD = 32;
	private static final int CHIP = 26;
	private static final int GAP = 8;
	private static final int ROW = 48;
	private static final int ROW_GAP = 4;
	private static final int FOOTER = 56;
	private static final int BUTTON = 32;
	private static final int ROW_BUTTON = 28;
	private static final int DESCRIPTION_LINES = 2;
	private static final long CARET_BLINK_MILLIS = 530;

	private FontsSheet() {
	}

	static void paint(Ui ui, FontBrowser browser, SettingsSheet.Bounds bounds, Runnable close, int mouseX, int mouseY) {
		ui.surface(bounds.x(), bounds.y(), bounds.width(), bounds.height(), ui.px(12));
		ui.onClick(bounds.x(), bounds.y(), bounds.width(), bounds.height(), () -> { });
		FontCatalog catalog = browser.catalog();
		int innerX = bounds.x() + ui.px(PADDING);
		int innerWidth = bounds.width() - 2 * ui.px(PADDING);

		int y = paintHeader(ui, catalog, bounds, close, innerX, innerWidth, mouseX, mouseY);
		paintSearch(ui, browser, innerX, y, innerWidth);
		y += ui.px(FIELD) + ui.px(GAP);
		y = paintChips(ui, browser, innerX, y, innerWidth, mouseX, mouseY);

		int footerTop = bounds.y() + bounds.height() - ui.px(FOOTER);
		paintRows(ui, browser, bounds, y + ui.px(GAP), footerTop - ui.px(GAP), mouseX, mouseY);
		paintFooter(ui, browser, bounds, footerTop, close, mouseX, mouseY);
	}

	private static int paintHeader(Ui ui, FontCatalog catalog, SettingsSheet.Bounds bounds, Runnable close, int x,
			int width, int mouseX, int mouseY) {
		int line = ui.px(CLOSE);
		int top = bounds.y() + ui.px(HEADER_TOP);
		ui.font(Face.SEMIBOLD, 16).drawCentered(ui.renderer(), GameGuiTexts.FONTS_TITLE.get(), x, top, line,
			Theme.FOREGROUND);
		ui.iconButton(Icon.CLOSE, bounds.x() + bounds.width() - ui.px(12) - line, top, line, mouseX, mouseY, close);

		boolean isFailed = catalog.load() == FontCatalog.Load.FAILED;
		String text = switch (catalog.load()) {
			case LOADING -> GameGuiTexts.FONTS_LOADING.get();
			case FAILED -> GameGuiTexts.FONTS_FAILED.get();
			case READY -> GameGuiTexts.FONTS_DESCRIPTION.get();
		};
		UiFont font = ui.font(Face.REGULAR, 12);
		int textY = top + line + ui.px(4);
		for (String part : TextWrap.wrap(text, width, DESCRIPTION_LINES, font::width)) {
			font.draw(ui.renderer(), part, x, textY, isFailed ? Theme.WARNING : Theme.MUTED_FOREGROUND);
			textY += font.lineHeight();
		}
		int bottom = textY + ui.px(12);
		ui.renderer().rect(bounds.x() + ui.border(), bottom - ui.border(), bounds.width() - 2 * ui.border(), ui.border(),
			Theme.BORDER);
		return bottom + ui.px(GAP) + ui.px(4);
	}

	private static void paintSearch(Ui ui, FontBrowser browser, int x, int y, int width) {
		int height = ui.px(FIELD);
		ui.renderer().roundRect(x, y, width, height, ui.px(6), ui.border(), Theme.RING, Theme.BACKGROUND);
		int iconSize = ui.px(14);
		ui.icon(Icon.SEARCH, x + ui.px(10), y + (height - iconSize) / 2, iconSize, Theme.MUTED_FOREGROUND);
		UiFont font = ui.font(Face.REGULAR, 13);
		int textX = x + ui.px(30);
		String query = browser.query();
		if (query.isEmpty()) {
			font.drawCentered(ui.renderer(), GameGuiTexts.FONTS_SEARCH.get(), textX, y, height, Theme.MUTED_FOREGROUND);
		} else {
			font.drawCentered(ui.renderer(), query, textX, y, height, Theme.FOREGROUND);
		}
		if (System.currentTimeMillis() / CARET_BLINK_MILLIS % 2 == 0) {
			ui.renderer().rect(textX + font.width(query) + 1, y + ui.px(8), ui.border(), height - ui.px(16), Theme.FOREGROUND);
		}
		ui.onClick(x, y, width, height, () -> { });
	}

	/** The filters, in as many lines as they need; returns the bottom of the last. */
	private static int paintChips(Ui ui, FontBrowser browser, int x, int y, int width, int mouseX, int mouseY) {
		int height = ui.px(CHIP);
		int gap = ui.px(6);
		int chipX = x;
		int chipY = y;
		List<String> filters = new ArrayList<>();
		filters.add(null);
		filters.addAll(FontListing.CATEGORIES);
		for (String filter : filters) {
			String label = categoryLabel(filter);
			int chipWidth = ui.buttonWidth(label, null, false);
			if (chipX > x && chipX + chipWidth > x + width) {
				chipX = x;
				chipY += height + gap;
			}
			boolean isActive = Objects.equals(filter, browser.category());
			ui.button(label, null, chipX, chipY, height, false, true, isActive, mouseX, mouseY,
				() -> browser.selectCategory(filter));
			chipX += chipWidth + gap;
		}
		return chipY + height;
	}

	static String categoryLabel(String category) {
		if (category == null) {
			return GameGuiTexts.FONT_ALL.get();
		}
		return switch (category) {
			case "sans-serif" -> GameGuiTexts.FONT_SANS_SERIF.get();
			case "serif" -> GameGuiTexts.FONT_SERIF.get();
			case "monospace" -> GameGuiTexts.FONT_MONOSPACE.get();
			case "display" -> GameGuiTexts.FONT_DISPLAY.get();
			case "handwriting" -> GameGuiTexts.FONT_HANDWRITING.get();
			default -> category;
		};
	}

	private static void paintRows(Ui ui, FontBrowser browser, SettingsSheet.Bounds bounds, int top, int bottom,
			int mouseX, int mouseY) {
		int step = ui.px(ROW) + ui.px(ROW_GAP);
		browser.setPageSize((bottom - top + ui.px(ROW_GAP)) / step);
		FontCatalog catalog = browser.catalog();
		int x = bounds.x() + ui.px(PADDING - 8);
		int width = bounds.width() - 2 * ui.px(PADDING - 8);
		if (catalog.load() == FontCatalog.Load.FAILED) {
			String retry = GameGuiTexts.FONT_RETRY.get();
			ui.button(retry, null, x + ui.px(8), top, ui.px(BUTTON), false, true, false, mouseX, mouseY, catalog::open);
			return;
		}
		List<Entry> page = browser.pageEntries();
		if (page.isEmpty() && catalog.load() == FontCatalog.Load.READY) {
			ui.font(Face.REGULAR, 13).draw(ui.renderer(), GameGuiTexts.FONTS_NO_MATCH.get(), x + ui.px(8), top + ui.px(8),
				Theme.MUTED_FOREGROUND);
			return;
		}
		int y = top;
		for (Entry entry : page) {
			paintRow(ui, catalog, entry, x, y, width, mouseX, mouseY);
			y += step;
		}
	}

	private static void paintRow(Ui ui, FontCatalog catalog, Entry entry, int x, int y, int width, int mouseX, int mouseY) {
		int height = ui.px(ROW);
		if (Ui.inside(mouseX, mouseY, x, y, width, height)) {
			ui.renderer().roundRect(x, y, width, height, ui.px(8), Theme.MUTED);
		}
		Status status = catalog.status(entry.id());
		int inset = ui.px(10);
		int right = x + width - inset;
		int controlWidth = paintStatus(ui, catalog, entry, status, right, y, height, mouseX, mouseY);

		int textWidth = right - controlWidth - ui.px(GAP) - (x + inset);
		UiFont name = ui.font(Face.MEDIUM, 13);
		UiFont note = ui.font(Face.REGULAR, 11);
		int blockHeight = name.lineHeight() + ui.px(2) + note.lineHeight();
		int textY = y + (height - blockHeight) / 2;
		name.draw(ui.renderer(), TextWrap.wrap(entry.family(), textWidth, 1, name::width).get(0), x + inset, textY,
			Theme.FOREGROUND);
		boolean isFailed = status == Status.FAILED;
		String detail = isFailed ? problemText(catalog, entry) : categoryLabel(entry.category());
		note.draw(ui.renderer(), TextWrap.wrap(detail, textWidth, 1, note::width).get(0), x + inset,
			textY + name.lineHeight() + ui.px(2), isFailed ? Theme.WARNING : Theme.MUTED_FOREGROUND);
	}

	private static String problemText(FontCatalog catalog, Entry entry) {
		FontCatalog.Problem problem = catalog.problem(entry.id());
		if (problem == null) {
			return GameGuiTexts.FONT_DOWNLOAD_FAILED.get();
		}
		return switch (problem) {
			case DOWNLOAD -> GameGuiTexts.FONT_DOWNLOAD_FAILED.get();
			case TOO_BIG -> GameGuiTexts.FONT_TOO_BIG.get();
			case UNUSABLE -> GameGuiTexts.FONT_UNUSABLE.get();
			case MISSING -> GameGuiTexts.FONT_MISSING.get();
		};
	}

	/** The button or label for the font's state, ending at {@code right}; returns its width. */
	private static int paintStatus(Ui ui, FontCatalog catalog, Entry entry, Status status, int right, int y, int height,
			int mouseX, int mouseY) {
		int size = ui.px(ROW_BUTTON);
		int buttonY = y + (height - size) / 2;
		Runnable use = () -> catalog.use(entry.id());
		switch (status) {
			case AVAILABLE -> {
				return button(ui, GameGuiTexts.FONT_INSTALL.get(), true, right, buttonY, size, mouseX, mouseY, use);
			}
			case INSTALLED -> {
				return button(ui, GameGuiTexts.FONT_USE.get(), false, right, buttonY, size, mouseX, mouseY, use);
			}
			case FAILED -> {
				FontCatalog.Problem problem = catalog.problem(entry.id());
				return problem == null || problem.canRetry()
					? button(ui, GameGuiTexts.FONT_RETRY.get(), false, right, buttonY, size, mouseX, mouseY, use) : 0;
			}
			case DOWNLOADING -> {
				return label(ui, GameGuiTexts.FONT_DOWNLOADING.get(), null, right, y, height, Theme.MUTED_FOREGROUND);
			}
			default -> {
				return label(ui, GameGuiTexts.FONT_IN_USE.get(), Icon.CHECK, right, y, height, Theme.FOREGROUND);
			}
		}
	}

	private static int button(Ui ui, String text, boolean primary, int right, int y, int size, int mouseX, int mouseY,
			Runnable action) {
		int width = ui.buttonWidth(text, null, primary);
		ui.button(text, null, right - width, y, size, primary, !primary, false, mouseX, mouseY, action);
		return width;
	}

	private static int label(Ui ui, String text, Icon icon, int right, int y, int height, int color) {
		UiFont font = ui.font(Face.MEDIUM, 12);
		int iconSize = icon == null ? 0 : ui.px(14);
		int width = font.width(text) + (icon == null ? 0 : iconSize + ui.px(6));
		int x = right - width;
		if (icon != null) {
			ui.icon(icon, x, y + (height - iconSize) / 2, iconSize, color);
			x += iconSize + ui.px(6);
		}
		font.drawCentered(ui.renderer(), text, x, y, height, color);
		return width;
	}

	private static void paintFooter(Ui ui, FontBrowser browser, SettingsSheet.Bounds bounds, int top, Runnable close,
			int mouseX, int mouseY) {
		int padding = ui.px(PADDING);
		int height = ui.px(BUTTON);
		int y = top + (ui.px(FOOTER) - height) / 2;
		ui.renderer().rect(bounds.x() + ui.border(), top, bounds.width() - 2 * ui.border(), ui.border(), Theme.BORDER);

		int doneX = bounds.x() + bounds.width() - padding - ui.buttonWidth(GuiTexts.DONE.get(), null, true);
		ui.button(GuiTexts.DONE.get(), null, doneX, y, height, true, false, false, mouseX, mouseY, close);

		int x = bounds.x() + padding;
		x += ui.px(GAP) / 2 + ui.button(GameGuiTexts.FONTS_PREVIOUS.get(), null, x, y, height, false, true, false, mouseX,
			mouseY, () -> browser.turnPage(-1));
		x += ui.px(GAP) / 2 + ui.button(GameGuiTexts.FONTS_NEXT.get(), null, x, y, height, false, true, false, mouseX,
			mouseY, () -> browser.turnPage(1));
		String page = GameGuiTexts.FONTS_PAGE.format(browser.page() + 1, browser.pageCount());
		UiFont font = ui.font(Face.REGULAR, 12);
		int labelX = x + ui.px(GAP);
		if (labelX + font.width(page) < doneX - ui.px(GAP)) {
			font.drawCentered(ui.renderer(), page, labelX, y, height, Theme.MUTED_FOREGROUND);
		}
	}
}
