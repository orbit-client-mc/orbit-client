package me.hazch.pvpclient.gui.screen;

import java.util.List;

import me.hazch.pvpclient.gui.render.Icon;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;

/**
 * A settings sheet: what is being configured (with its switch), the rows, which scroll, and a footer of actions.
 * Shown at the side of the module screen and over the game in the HUD editor.
 */
final class SettingsSheet {

	private static final int PADDING = 20;
	private static final int FOOTER = 56;
	private static final int BUTTON = 32;
	private static final int BUTTON_GAP = 8;
	private static final int CLOSE = 28;
	private static final int SWITCH_WIDTH = 36;
	private static final int SWITCH_HEIGHT = 20;
	private static final int HEADER_TOP = 16;
	private static final int HEADER_BOTTOM = 14;
	private static final int DESCRIPTION_GAP = 4;
	private static final int DESCRIPTION_LINES = 2;
	private static final int BODY_BOTTOM = 10;
	private static final int SCROLLBAR = 3;

	/** The switch in the header. */
	record Toggle(boolean isOn, Runnable flip) {
	}

	/** @param toggle null for something that is not switched on and off here */
	record Header(String title, String description, Toggle toggle, Runnable close) {
	}

	record Action(String label, Icon icon, boolean primary, Runnable run) {
	}

	record Bounds(int x, int y, int width, int height) {
	}

	private SettingsSheet() {
	}

	/** Height that shows every row without scrolling. */
	static int naturalHeight(Ui ui, SettingsForm form, Header header, List<SheetRow> rows, int width) {
		int inner = width - 2 * ui.px(PADDING);
		return headerHeight(ui, header, width) + form.height(ui, rows, inner) + ui.px(BODY_BOTTOM) + ui.px(FOOTER);
	}

	/**
	 * @param owner   key of what is configured, so that switches animate on their own
	 * @param leading footer actions on the left
	 * @param trailing footer actions on the right
	 * @return how far the rows can scroll, in pixels
	 */
	static float paint(Ui ui, SettingsForm form, String owner, Header header, List<SheetRow> rows, List<Action> leading,
			List<Action> trailing, Bounds bounds, float scroll, int mouseX, int mouseY) {
		ui.surface(bounds.x(), bounds.y(), bounds.width(), bounds.height(), ui.px(12));
		ui.onClick(bounds.x(), bounds.y(), bounds.width(), bounds.height(), () -> { });

		int headerHeight = headerHeight(ui, header, bounds.width());
		int footerTop = bounds.y() + bounds.height() - ui.px(FOOTER);
		paintBody(ui, form, owner, rows, bounds, bounds.y() + headerHeight, footerTop, scroll, mouseX, mouseY);
		paintHeader(ui, owner, header, bounds, headerHeight, mouseX, mouseY);
		paintFooter(ui, leading, trailing, bounds, footerTop, mouseX, mouseY);
		return maxScroll(ui, form, rows, bounds.width(), footerTop - bounds.y() - headerHeight);
	}

	private static float maxScroll(Ui ui, SettingsForm form, List<SheetRow> rows, int width, int bodyHeight) {
		return Math.max(0, form.height(ui, rows, width - 2 * ui.px(PADDING)) + ui.px(BODY_BOTTOM) - bodyHeight);
	}

	private static void paintBody(Ui ui, SettingsForm form, String owner, List<SheetRow> rows, Bounds bounds, int top,
			int bottom, float scroll, int mouseX, int mouseY) {
		int padding = ui.px(PADDING);
		int height = bottom - top;
		float max = maxScroll(ui, form, rows, bounds.width(), height);
		int offset = Math.round(Math.max(0, Math.min(scroll, max)));
		boolean isMouseInside = mouseY >= top && mouseY < bottom;
		ui.clip(bounds.x(), top, bounds.width(), height);
		form.paint(ui, owner, rows, bounds.x() + padding, top - offset, bounds.width() - 2 * padding,
			isMouseInside ? mouseX : -1, mouseY);
		if (max > 0) {
			float content = height + max;
			int thumb = Math.max(ui.px(24), Math.round(height * height / content));
			int thumbY = top + Math.round((height - thumb) * (offset / max));
			ui.renderer().roundRect(bounds.x() + bounds.width() - ui.px(SCROLLBAR + 4), thumbY, ui.px(SCROLLBAR), thumb,
				ui.px(2), Theme.BORDER_HOVER);
		}
		ui.unclip();
	}

	private static List<String> description(Ui ui, Header header, int width) {
		if (header.description().isBlank()) {
			return List.of();
		}
		UiFont font = ui.font(Face.REGULAR, 12);
		return TextWrap.wrap(header.description(), width - 2 * ui.px(PADDING), DESCRIPTION_LINES, font::width);
	}

	private static int headerHeight(Ui ui, Header header, int width) {
		int lines = description(ui, header, width).size();
		int description = lines == 0 ? 0 : ui.px(DESCRIPTION_GAP) + lines * ui.font(Face.REGULAR, 12).lineHeight();
		return ui.px(HEADER_TOP) + ui.px(CLOSE) + description + ui.px(HEADER_BOTTOM);
	}

	private static void paintHeader(Ui ui, String owner, Header header, Bounds bounds, int height, int mouseX,
			int mouseY) {
		int padding = ui.px(PADDING);
		int x = bounds.x() + padding;
		int right = bounds.x() + bounds.width();
		int line = ui.px(CLOSE);
		int top = bounds.y() + ui.px(HEADER_TOP);
		ui.font(Face.SEMIBOLD, 16).drawCentered(ui.renderer(), header.title(), x, top, line, Theme.FOREGROUND);

		int close = ui.px(CLOSE);
		int closeX = right - ui.px(12) - close;
		ui.iconButton(Icon.CLOSE, closeX, top, close, mouseX, mouseY, header.close());
		Toggle toggle = header.toggle();
		if (toggle != null) {
			int switchWidth = ui.px(SWITCH_WIDTH);
			int switchHeight = ui.px(SWITCH_HEIGHT);
			int switchX = closeX - ui.px(10) - switchWidth;
			int switchY = top + (line - switchHeight) / 2;
			ui.toggleSwitch(owner + ".header", toggle.isOn(), switchX, switchY, switchWidth, switchHeight);
			ui.onClick(switchX, top, switchWidth, line, toggle.flip());
		}

		UiFont font = ui.font(Face.REGULAR, 12);
		int textY = top + line + ui.px(DESCRIPTION_GAP);
		for (String text : description(ui, header, bounds.width())) {
			font.draw(ui.renderer(), text, x, textY, Theme.MUTED_FOREGROUND);
			textY += font.lineHeight();
		}
		ui.renderer().rect(bounds.x() + ui.border(), bounds.y() + height - ui.border(), bounds.width() - 2 * ui.border(),
			ui.border(), Theme.BORDER);
	}

	private static void paintFooter(Ui ui, List<Action> leading, List<Action> trailing, Bounds bounds, int top,
			int mouseX, int mouseY) {
		int padding = ui.px(PADDING);
		int height = ui.px(BUTTON);
		int y = top + (ui.px(FOOTER) - height) / 2;
		ui.renderer().rect(bounds.x() + ui.border(), top, bounds.width() - 2 * ui.border(), ui.border(), Theme.BORDER);
		int left = bounds.x() + padding;
		for (Action action : leading) {
			left += paintAction(ui, action, left, y, height, mouseX, mouseY) + ui.px(BUTTON_GAP);
		}
		int right = bounds.x() + bounds.width() - padding;
		for (int i = trailing.size() - 1; i >= 0; i--) {
			Action action = trailing.get(i);
			right -= ui.buttonWidth(action.label(), action.icon(), action.primary());
			paintAction(ui, action, right, y, height, mouseX, mouseY);
			right -= ui.px(BUTTON_GAP);
		}
	}

	private static int paintAction(Ui ui, Action action, int x, int y, int height, int mouseX, int mouseY) {
		return ui.button(action.label(), action.icon(), x, y, height, action.primary(), !action.primary(), false, mouseX,
			mouseY, action.run());
	}
}
