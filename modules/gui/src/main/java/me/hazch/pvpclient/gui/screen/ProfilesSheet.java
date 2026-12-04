package me.hazch.pvpclient.gui.screen;

import java.util.List;

import me.hazch.pvpclient.gui.render.Icon;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;

/**
 * Draws {@link ProfilesPanel} as a sheet at the side of the module screen: a row per profile (a click switches to
 * it), with rename and delete on each, and "Nuevo perfil" at the foot. Typing a name and confirming a delete happen
 * in the row itself.
 */
final class ProfilesSheet {

	private static final String TITLE = "Perfiles";
	private static final String DESCRIPTION = "Cada perfil guarda sus módulos, ajustes y HUD. Lo que cambias se guarda en el activo.";
	private static final String UNAVAILABLE = "No disponibles: algún archivo de ajustes es de una versión más nueva de Orbit.";
	private static final String NEW_PROFILE = "Nuevo perfil";
	private static final String DONE = "Listo";
	private static final String CANCEL = "Cancelar";

	private static final int PADDING = 20;
	private static final int HEADER_TOP = 16;
	private static final int CLOSE = 28;
	private static final int GAP = 8;
	private static final int ROW = 44;
	private static final int ROW_GAP = 4;
	private static final int ROW_BUTTON = 28;
	private static final int FOOTER = 56;
	private static final int BUTTON = 32;
	private static final int CHECK = 16;
	private static final int LINES = 3;
	private static final long CARET_BLINK_MILLIS = 530;

	private ProfilesSheet() {
	}

	/** @return how far the rows can scroll, in pixels */
	static float paint(Ui ui, ProfilesPanel panel, SettingsSheet.Bounds bounds, float scroll, Runnable close, int mouseX,
			int mouseY) {
		ui.surface(bounds.x(), bounds.y(), bounds.width(), bounds.height(), ui.px(12));
		ui.onClick(bounds.x(), bounds.y(), bounds.width(), bounds.height(), () -> { });
		int headerHeight = paintHeader(ui, panel, bounds, close, mouseX, mouseY);
		int footerTop = bounds.y() + bounds.height() - ui.px(FOOTER);
		float maxScroll = paintRows(ui, panel, bounds, bounds.y() + headerHeight, footerTop, scroll, mouseX, mouseY);
		paintFooter(ui, panel, bounds, footerTop, close, mouseX, mouseY);
		return maxScroll;
	}

	private static int paintHeader(Ui ui, ProfilesPanel panel, SettingsSheet.Bounds bounds, Runnable close, int mouseX,
			int mouseY) {
		int x = bounds.x() + ui.px(PADDING);
		int line = ui.px(CLOSE);
		int top = bounds.y() + ui.px(HEADER_TOP);
		ui.font(Face.SEMIBOLD, 16).drawCentered(ui.renderer(), TITLE, x, top, line, Theme.FOREGROUND);
		ui.iconButton(Icon.CLOSE, bounds.x() + bounds.width() - ui.px(12) - line, top, line, mouseX, mouseY, close);

		int textY = top + line + ui.px(4);
		textY = paintText(ui, panel.isAvailable() ? DESCRIPTION : UNAVAILABLE, x, textY,
			bounds.width() - 2 * ui.px(PADDING), panel.isAvailable() ? Theme.MUTED_FOREGROUND : Theme.WARNING);
		int bottom = textY + ui.px(14);
		ui.renderer().rect(bounds.x() + ui.border(), bottom - ui.border(), bounds.width() - 2 * ui.border(), ui.border(),
			Theme.BORDER);
		return bottom - bounds.y();
	}

	private static int paintText(Ui ui, String text, int x, int y, int width, int color) {
		UiFont font = ui.font(Face.REGULAR, 12);
		int lineY = y;
		for (String line : TextWrap.wrap(text, width, LINES, font::width)) {
			font.draw(ui.renderer(), line, x, lineY, color);
			lineY += font.lineHeight();
		}
		return lineY;
	}

	private static float paintRows(Ui ui, ProfilesPanel panel, SettingsSheet.Bounds bounds, int top, int bottom,
			float scroll, int mouseX, int mouseY) {
		if (!panel.isAvailable()) {
			return 0;
		}
		List<String> names = panel.names();
		boolean isCreating = panel.mode() == ProfilesPanel.Mode.CREATE;
		int x = bounds.x() + ui.px(PADDING - 8);
		int width = bounds.width() - 2 * ui.px(PADDING - 8);
		int step = ui.px(ROW) + ui.px(ROW_GAP);
		int errorHeight = panel.error() == null ? 0 : ui.px(GAP) + 2 * ui.font(Face.REGULAR, 12).lineHeight();
		int content = ui.px(GAP) + (names.size() + (isCreating ? 1 : 0)) * step + errorHeight;
		float maxScroll = Math.max(0, content - (bottom - top));
		// The row for a new profile is the last one: keep it in sight while its name is typed.
		int offset = Math.round(isCreating ? maxScroll : Math.max(0, Math.min(scroll, maxScroll)));

		ui.clip(bounds.x(), top, bounds.width(), bottom - top);
		int pointerX = mouseY >= top && mouseY < bottom ? mouseX : -1;
		int y = top + ui.px(GAP) - offset;
		for (String name : names) {
			paintRow(ui, panel, name, x, y, width, pointerX, mouseY);
			y += step;
		}
		if (isCreating) {
			paintNameRow(ui, panel, "Crear", x, y, width, pointerX, mouseY);
			y += step;
		}
		if (panel.error() != null) {
			paintText(ui, panel.error(), x + ui.px(8), y + ui.px(GAP) / 2, width - ui.px(16), Theme.WARNING);
		}
		ui.unclip();
		return maxScroll;
	}

	private static void paintRow(Ui ui, ProfilesPanel panel, String name, int x, int y, int width, int mouseX,
			int mouseY) {
		if (name.equals(panel.target()) && panel.mode() == ProfilesPanel.Mode.RENAME) {
			paintNameRow(ui, panel, "Guardar", x, y, width, mouseX, mouseY);
			return;
		}
		if (name.equals(panel.target()) && panel.mode() == ProfilesPanel.Mode.DELETE) {
			paintDeleteRow(ui, panel, name, x, y, width, mouseX, mouseY);
			return;
		}
		int height = ui.px(ROW);
		boolean isActive = name.equals(panel.active());
		boolean isHovered = Ui.inside(mouseX, mouseY, x, y, width, height);
		if (isActive || isHovered) {
			ui.renderer().roundRect(x, y, width, height, ui.px(8), Theme.MUTED);
		}
		ui.onClick(x, y, width, height, () -> panel.select(name));
		int check = ui.px(CHECK);
		if (isActive) {
			ui.icon(Icon.CHECK, x + ui.px(10), y + (height - check) / 2, check, Theme.FOREGROUND);
		}
		ui.font(isActive ? Face.SEMIBOLD : Face.MEDIUM, 13).drawCentered(ui.renderer(), name,
			x + ui.px(10) + check + ui.px(10), y, height, isActive ? Theme.FOREGROUND : Theme.FOREGROUND_SOFT);

		int size = ui.px(ROW_BUTTON);
		int buttonY = y + (height - size) / 2;
		int right = x + width - ui.px(8) - size;
		if (panel.canDelete()) {
			ui.iconButton(Icon.TRASH, right, buttonY, size, mouseX, mouseY, () -> panel.askDelete(name));
			right -= size + ui.px(ROW_GAP);
		}
		ui.iconButton(Icon.PENCIL, right, buttonY, size, mouseX, mouseY, () -> panel.startRename(name));
	}

	private static void paintNameRow(Ui ui, ProfilesPanel panel, String confirm, int x, int y, int width, int mouseX,
			int mouseY) {
		int height = ui.px(ROW);
		int button = ui.px(BUTTON);
		int buttonY = y + (height - button) / 2;
		int right = paintConfirm(ui, panel, confirm, x + width, buttonY, button, mouseX, mouseY);
		int fieldWidth = right - ui.px(GAP) - x;
		ui.renderer().roundRect(x, buttonY, fieldWidth, button, ui.px(6), ui.border(), Theme.RING, Theme.BACKGROUND);

		UiFont font = ui.font(Face.REGULAR, 13);
		int textX = x + ui.px(10);
		int textWidth = font.width(panel.draft());
		if (panel.isDraftSelected()) {
			ui.renderer().rect(textX - ui.px(2), buttonY + ui.px(7), textWidth + ui.px(4), button - ui.px(14),
				Theme.BORDER_HOVER);
		}
		font.drawCentered(ui.renderer(), panel.draft(), textX, buttonY, button, Theme.FOREGROUND);
		if (!panel.isDraftSelected() && System.currentTimeMillis() / CARET_BLINK_MILLIS % 2 == 0) {
			ui.renderer().rect(textX + textWidth + 1, buttonY + ui.px(8), ui.border(), button - ui.px(16),
				Theme.FOREGROUND);
		}
		ui.onClick(x, buttonY, fieldWidth, button, () -> { });
	}

	private static void paintDeleteRow(Ui ui, ProfilesPanel panel, String name, int x, int y, int width, int mouseX,
			int mouseY) {
		int height = ui.px(ROW);
		ui.renderer().roundRect(x, y, width, height, ui.px(8), Theme.MUTED);
		int button = ui.px(BUTTON);
		int right = paintConfirm(ui, panel, "Borrar", x + width - ui.px(6), y + (height - button) / 2, button, mouseX,
			mouseY);
		UiFont font = ui.font(Face.MEDIUM, 13);
		int textX = x + ui.px(10);
		String question = TextWrap.wrap("¿Borrar «" + name + "»?", right - ui.px(GAP) - textX, 1, font::width).get(0);
		font.drawCentered(ui.renderer(), question, textX, y, height, Theme.FOREGROUND);
	}

	/** "Cancelar" and the confirming button, ending at {@code end}; returns where they start. */
	private static int paintConfirm(Ui ui, ProfilesPanel panel, String confirm, int end, int y, int height, int mouseX,
			int mouseY) {
		int confirmX = end - ui.buttonWidth(confirm, null, true);
		ui.button(confirm, null, confirmX, y, height, true, false, false, mouseX, mouseY, panel::confirm);
		int cancelX = confirmX - ui.px(ROW_GAP) - ui.buttonWidth(CANCEL, null, false);
		ui.button(CANCEL, null, cancelX, y, height, false, false, false, mouseX, mouseY, panel::cancel);
		return cancelX;
	}

	private static void paintFooter(Ui ui, ProfilesPanel panel, SettingsSheet.Bounds bounds, int top, Runnable close,
			int mouseX, int mouseY) {
		int padding = ui.px(PADDING);
		int height = ui.px(BUTTON);
		int y = top + (ui.px(FOOTER) - height) / 2;
		ui.renderer().rect(bounds.x() + ui.border(), top, bounds.width() - 2 * ui.border(), ui.border(), Theme.BORDER);
		if (panel.canCreate()) {
			ui.button(NEW_PROFILE, Icon.PLUS, bounds.x() + padding, y, height, false, true, false, mouseX, mouseY,
				panel::startCreate);
		}
		int doneX = bounds.x() + bounds.width() - padding - ui.buttonWidth(DONE, null, true);
		ui.button(DONE, null, doneX, y, height, true, false, false, mouseX, mouseY, close);
	}
}
