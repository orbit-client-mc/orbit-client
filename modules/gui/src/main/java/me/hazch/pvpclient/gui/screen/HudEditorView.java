package me.hazch.pvpclient.gui.screen;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudGeometry;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.gui.render.Icon;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;

/**
 * Draws the {@link HudEditorScreen} chrome in real pixels over the elements: centre and snap guides, element
 * outlines (the selected one with handles), the selected element's dialog and the bottom toolbar.
 */
final class HudEditorView {

	private static final int DIALOG_WIDTH = 300;
	private static final int DIALOG_HEADER = 62;
	private static final int SCALE_ROW = 58;
	private static final int DIALOG_FOOTER = 56;
	private static final int DIALOG_PADDING = 16;
	private static final int DIALOG_GAP = 12;
	private static final int EDGE = 16;
	private static final int TOOLBAR_BOTTOM = 24;
	private static final int TOOLBAR_HEIGHT = 44;
	private static final int ADD_ROW = 34;

	private final Ui ui = new Ui();
	private final SettingsForm form = new SettingsForm();
	private int dialogX;
	private int dialogY;
	private int dialogWidth;
	private int dialogHeight;
	private float maxDialogScroll;

	void paint(HudEditorScreen screen, int width, int height, int mouseX, int mouseY, boolean buttonDown) {
		ui.drag(mouseX, buttonDown);
		form.commit(ui);
		ui.begin(width, height);
		int scale = screen.guiScale();

		ModuleHudElement dragged = screen.dragged();
		if (dragged == null) {
			ui.renderer().rect(width / 2.0F, 0, ui.border(), height, Theme.GUIDE);
			ui.renderer().rect(0, height / 2.0F, width, ui.border(), Theme.GUIDE);
		} else {
			paintDragGuides(screen, dragged, width, height);
		}

		ModuleHudElement selected = screen.selected();
		for (Map.Entry<String, HudGeometry.Box> entry : screen.boxes().entrySet()) {
			boolean isDragged = dragged != null && dragged.key().equals(entry.getKey());
			boolean isSelected = selected != null && selected.key().equals(entry.getKey());
			paintOutline(entry.getValue(), scale, isSelected, isDragged, mouseX, mouseY);
		}
		if (dragged != null && screen.boxes().containsKey(dragged.key())) {
			paintReadout(dragged, screen.boxes().get(dragged.key()), scale, width, height);
			paintHint(width, "Ctrl: sin imán · Shift: un solo eje · Flechas: 1 px");
		} else if (!screen.boxes().isEmpty() && !screen.dialogOpen()) {
			paintHint(width, "Arrastra para mover · Rueda: escala · Clic derecho: ajustes");
		}
		if (screen.boxes().isEmpty()) {
			UiFont text = ui.font(Face.MEDIUM, 14);
			String message = "El HUD está vacío. Usa «Añadir elemento».";
			text.draw(ui.renderer(), message, (width - text.width(message)) / 2.0F, height / 2.0F - ui.px(40), Theme.FOREGROUND);
		}

		dialogWidth = 0;
		if (selected != null && screen.dialogOpen() && !screen.isDragging() && screen.boxes().containsKey(selected.key())) {
			paintDialog(screen, selected, screen.boxes().get(selected.key()), width, height, mouseX, mouseY);
		}
		paintToolbar(screen, width, height, mouseX, mouseY);
		ui.end();
	}

	boolean press(int x, int y) {
		return ui.press(x, y);
	}

	boolean overDialog(int x, int y) {
		return dialogWidth > 0 && Ui.inside(x, y, dialogX, dialogY, dialogWidth, dialogHeight);
	}

	float maxDialogScroll() {
		return maxDialogScroll;
	}

	float scrollStep() {
		return ui.px(40);
	}

	private void paintOutline(HudGeometry.Box box, int scale, boolean selected, boolean dragged, int mouseX, int mouseY) {
		int pad = dragged ? 0 : ui.px(3);
		int x = Math.round(box.x() * scale) - pad;
		int y = Math.round(box.y() * scale) - pad;
		int width = Math.round(box.width() * scale) + 2 * pad;
		int height = Math.round(box.height() * scale) + 2 * pad;
		if (dragged) {
			ui.outline(x, y, width, height, ui.border(), Theme.SNAP);
		} else if (selected) {
			ui.outline(x, y, width, height, ui.border() * 2, Theme.ACCENT);
			int handle = ui.px(8);
			for (int corner = 0; corner < 4; corner++) {
				int hx = (corner % 2 == 0 ? x : x + width) - handle / 2;
				int hy = (corner < 2 ? y : y + height) - handle / 2;
				ui.renderer().roundRect(hx, hy, handle, handle, ui.px(2), ui.border(), Theme.ACCENT_FOREGROUND, Theme.ACCENT);
			}
		} else {
			boolean hover = Ui.inside(mouseX, mouseY, x, y, width, height);
			ui.outline(x, y, width, height, ui.border(), hover ? Theme.GUIDE_ACTIVE : Theme.OUTLINE);
		}
	}

	// Guides while dragging.

	/**
	 * Anchor zones (thirds of the screen, the one the element anchors to lit), margins, the hotbar, the snapped
	 * guides as rose segments between the element and what it lines up with, and the anchor point.
	 */
	private void paintDragGuides(HudEditorScreen screen, ModuleHudElement dragged, int width, int height) {
		int scale = screen.guiScale();
		int line = ui.border();
		for (int third = 1; third < 3; third++) {
			dashedVertical(width * third / 3.0F, 0, height, Theme.GUIDE_FAINT);
			dashedHorizontal(0, width, height * third / 3.0F, Theme.GUIDE_FAINT);
		}
		HudAnchor anchor = ClientHud.placement(dragged).anchor();
		float zoneX = anchor.fractionX() * 2 * width / 3.0F;
		float zoneY = anchor.fractionY() * 2 * height / 3.0F;
		ui.renderer().rect(zoneX, zoneY, width / 3.0F, height / 3.0F, Theme.ZONE);

		float margin = HudGuides.MARGIN * scale;
		dashedVertical(margin, 0, height, Theme.GUIDE_FAINT);
		dashedVertical(width - margin, 0, height, Theme.GUIDE_FAINT);
		dashedHorizontal(0, width, margin, Theme.GUIDE_FAINT);
		dashedHorizontal(0, width, height - margin, Theme.GUIDE_FAINT);
		float hotbarLeft = (screen.guiWidth() / 2.0F - HudGuides.HOTBAR_HALF_WIDTH) * scale;
		float hotbarTop = (screen.guiHeight() - HudGuides.HOTBAR_HEIGHT) * scale;
		ui.outline(Math.round(hotbarLeft), Math.round(hotbarTop), HudGuides.HOTBAR_HALF_WIDTH * 2 * scale,
			HudGuides.HOTBAR_HEIGHT * scale, line, Theme.GUIDE_FAINT);

		HudGeometry.Box box = screen.boxes().get(dragged.key());
		HudSnap.Line vertical = screen.guideX();
		if (vertical != null && box != null) {
			float from = Math.min(vertical.from(), box.y());
			float to = Math.max(vertical.to(), box.y() + box.height());
			ui.renderer().rect(vertical.value() * scale - line / 2.0F, from * scale, line, (to - from) * scale, Theme.SNAP);
		}
		HudSnap.Line horizontal = screen.guideY();
		if (horizontal != null && box != null) {
			float from = Math.min(horizontal.from(), box.x());
			float to = Math.max(horizontal.to(), box.x() + box.width());
			ui.renderer().rect(from * scale, horizontal.value() * scale - line / 2.0F, (to - from) * scale, line, Theme.SNAP);
		}

		int dot = ui.px(8);
		float anchorX = Math.max(dot / 2.0F, Math.min(width - dot / 2.0F, anchor.fractionX() * width));
		float anchorY = Math.max(dot / 2.0F, Math.min(height - dot / 2.0F, anchor.fractionY() * height));
		ui.renderer().roundRect(anchorX - dot / 2.0F, anchorY - dot / 2.0F, dot, dot, dot / 2.0F, line,
			Theme.ACCENT_FOREGROUND, Theme.SNAP);
	}

	private void dashedVertical(float x, float top, float bottom, int argb) {
		int dash = ui.px(4);
		for (float y = top; y < bottom; y += 2 * dash) {
			ui.renderer().rect(x, y, ui.border(), Math.min(dash, bottom - y), argb);
		}
	}

	private void dashedHorizontal(float left, float right, float y, int argb) {
		int dash = ui.px(4);
		for (float x = left; x < right; x += 2 * dash) {
			ui.renderer().rect(x, y, Math.min(dash, right - x), ui.border(), argb);
		}
	}

	/** Anchor and offset of the dragged element, under it (or above when there is no room). */
	private void paintReadout(ModuleHudElement dragged, HudGeometry.Box box, int scale, int width, int height) {
		HudPlacement placement = ClientHud.placement(dragged);
		String text = AnchorNames.of(placement.anchor()) + "  " + placement.x() + ", " + placement.y();
		UiFont mono = ui.font(Face.MONO, 11);
		int pillHeight = ui.px(20);
		int pillWidth = mono.width(text) + ui.px(14);
		int gap = ui.px(6);
		float boxBottom = (box.y() + box.height()) * scale;
		float y = boxBottom + gap + pillHeight <= height ? boxBottom + gap : box.y() * scale - gap - pillHeight;
		float x = Math.max(0, Math.min(width - pillWidth, box.x() * scale));
		ui.renderer().roundRect(x, y, pillWidth, pillHeight, ui.px(5), Theme.SNAP);
		mono.drawCentered(ui.renderer(), text, x + ui.px(7), y, pillHeight, Theme.FOREGROUND);
	}

	private void paintHint(int width, String hint) {
		UiFont font = ui.font(Face.MEDIUM, 12);
		int pillHeight = ui.px(26);
		int pillWidth = font.width(hint) + ui.px(20);
		int x = (width - pillWidth) / 2;
		int y = ui.px(EDGE);
		ui.renderer().roundRect(x, y, pillWidth, pillHeight, pillHeight / 2.0F, ui.border(), Theme.BORDER, Theme.BACKGROUND);
		font.drawCentered(ui.renderer(), hint, x + ui.px(10), y, pillHeight, Theme.MUTED_FOREGROUND);
	}

	private void paintDialog(HudEditorScreen screen, ModuleHudElement element, HudGeometry.Box box, int width, int height,
			int mouseX, int mouseY) {
		int scale = screen.guiScale();
		int padding = ui.px(DIALOG_PADDING);
		int gap = ui.px(DIALOG_GAP);
		int edge = ui.px(EDGE);
		int bottomLimit = height - ui.px(TOOLBAR_BOTTOM + TOOLBAR_HEIGHT) - gap;
		List<Setting> settings = element.element().settings();
		int content = ui.px(SCALE_ROW + SettingsForm.designHeight(settings)) + padding;
		int chrome = ui.px(DIALOG_HEADER + DIALOG_FOOTER);
		dialogWidth = Math.min(ui.px(DIALOG_WIDTH), width - 2 * edge);
		dialogHeight = Math.min(content + chrome, bottomLimit - edge);

		int boxLeft = Math.round(box.x() * scale);
		int boxRight = Math.round((box.x() + box.width()) * scale);
		if (boxRight + gap + dialogWidth <= width - edge) {
			dialogX = boxRight + gap;
		} else if (boxLeft - gap - dialogWidth >= edge) {
			dialogX = boxLeft - gap - dialogWidth;
		} else {
			dialogX = (width - dialogWidth) / 2;
		}
		dialogY = Math.max(edge, Math.min(Math.round(box.y() * scale), bottomLimit - dialogHeight));
		int x = dialogX;
		int y = dialogY;
		ui.surface(x, y, dialogWidth, dialogHeight, ui.px(10));
		ui.onClick(x, y, dialogWidth, dialogHeight, () -> { });

		int bodyTop = y + ui.px(DIALOG_HEADER);
		int bodyHeight = dialogHeight - chrome;
		maxDialogScroll = Math.max(0, content - bodyHeight);
		int offset = Math.round(Math.min(screen.dialogScroll(), maxDialogScroll));
		boolean mouseInBody = mouseY >= bodyTop && mouseY < bodyTop + bodyHeight;
		int bodyMouseX = mouseInBody ? mouseX : -1;
		int innerX = x + padding;
		int innerWidth = dialogWidth - 2 * padding;

		ui.renderer().clip(x, bodyTop, dialogWidth, bodyHeight);
		int top = bodyTop - offset;
		HudPlacement placement = ClientHud.placement(element);
		int labelHeight = ui.px(22);
		ui.font(Face.MEDIUM, 13).drawCentered(ui.renderer(), "Escala", innerX, top, labelHeight, Theme.FOREGROUND);
		UiFont mono = ui.font(Face.MONO, 12);
		String value = String.format(Locale.ROOT, "%.2f×", placement.scale());
		mono.drawCentered(ui.renderer(), value, innerX + innerWidth - mono.width(value), top, labelHeight, Theme.MUTED_FOREGROUND);
		float range = HudPlacement.MAX_SCALE - HudPlacement.MIN_SCALE;
		ui.slider(innerX + ui.px(8), top + ui.px(26), innerWidth - ui.px(16), (placement.scale() - HudPlacement.MIN_SCALE) / range,
			fraction -> screen.rescale(element, (float) (HudPlacement.MIN_SCALE + fraction * range)));
		int divider = top + ui.px(SCALE_ROW) - ui.px(8);
		ui.renderer().rect(innerX, divider, innerWidth, ui.border(), Theme.BORDER);
		form.paint(ui, element.key(), settings, innerX, top + ui.px(SCALE_ROW), innerWidth, bodyMouseX, mouseY);
		ui.renderer().unclip();

		int footerTop = y + dialogHeight - ui.px(DIALOG_FOOTER);
		ui.onClick(x, y, dialogWidth, bodyTop - y, () -> { });
		ui.onClick(x, footerTop, dialogWidth, y + dialogHeight - footerTop, () -> { });

		UiFont title = ui.font(Face.SEMIBOLD, 14);
		title.draw(ui.renderer(), element.element().name(), innerX, y + ui.px(14), Theme.FOREGROUND);
		ui.font(Face.REGULAR, 12).draw(ui.renderer(), "Ajustes del elemento", innerX,
			y + ui.px(14) + title.lineHeight() + ui.px(2), Theme.MUTED_FOREGROUND);
		int close = ui.px(28);
		ui.iconButton(Icon.CLOSE, x + dialogWidth - ui.px(10) - close, y + ui.px(10), close, mouseX, mouseY,
			screen::closeDialog);

		ui.renderer().rect(x + ui.border(), footerTop, dialogWidth - 2 * ui.border(), ui.border(), Theme.BORDER);
		int buttonHeight = ui.px(32);
		int buttonY = footerTop + (ui.px(DIALOG_FOOTER) - buttonHeight) / 2;
		int left = innerX;
		left += ui.button("Centrar", null, left, buttonY, buttonHeight, false, true, false, mouseX, mouseY,
			() -> screen.center(element)) + ui.px(6);
		left += ui.button("Ocultar", null, left, buttonY, buttonHeight, false, false, false, mouseX, mouseY,
			() -> screen.hide(element)) + ui.px(6);
		int resetWidth = ui.buttonWidth("Restablecer", null, false);
		ui.button("Restablecer", null, x + dialogWidth - padding - resetWidth, buttonY, buttonHeight, false, false, false,
			mouseX, mouseY, () -> {
				SettingsForm.reset(settings);
				ClientHud.setPlacement(element, element.element().defaultPlacement().withVisible(true));
			});
	}

	private void paintToolbar(HudEditorScreen screen, int width, int height, int mouseX, int mouseY) {
		int inset = ui.px(6);
		int buttonHeight = ui.px(32);
		int gap = ui.px(4);
		String snap = "Imán a guías";
		String add = "Añadir elemento";
		String reset = "Restablecer";
		String done = "Hecho";
		int dividerSpace = ui.px(9);
		int total = 2 * inset + ui.buttonWidth(snap, Icon.GUIDES, false) + ui.buttonWidth(add, Icon.PLUS, false)
			+ ui.buttonWidth(reset, Icon.RESET, false) + ui.buttonWidth(done, null, true) + 3 * gap + dividerSpace;
		int toolbarHeight = buttonHeight + 2 * inset;
		int x = (width - total) / 2;
		int y = height - ui.px(TOOLBAR_BOTTOM) - toolbarHeight;
		ui.surface(x, y, total, toolbarHeight, ui.px(10));
		ui.onClick(x, y, total, toolbarHeight, () -> { });

		int left = x + inset;
		int top = y + inset;
		left += ui.button(snap, Icon.GUIDES, left, top, buttonHeight, false, false, screen.snapping(), mouseX, mouseY,
			screen::toggleSnapping) + gap;
		int addX = left;
		left += ui.button(add, Icon.PLUS, left, top, buttonHeight, false, false, screen.addOpen(), mouseX, mouseY,
			screen::toggleAdd) + gap;
		left += ui.button(reset, Icon.RESET, left, top, buttonHeight, false, false, false, mouseX, mouseY,
			screen::resetAll) + gap;
		ui.renderer().rect(left + ui.px(4), top + ui.px(6), ui.border(), buttonHeight - ui.px(12), Theme.BORDER);
		left += dividerSpace;
		ui.button(done, null, left, top, buttonHeight, true, false, false, mouseX, mouseY, screen::done);

		if (screen.addOpen()) {
			paintAddMenu(screen, addX, y - ui.px(8), mouseX, mouseY);
		}
	}

	/** Hidden elements, in a menu that opens upwards from {@code bottom}. */
	private void paintAddMenu(HudEditorScreen screen, int x, int bottom, int mouseX, int mouseY) {
		List<ModuleHudElement> hidden = screen.hidden();
		int inset = ui.px(4);
		int row = ui.px(ADD_ROW);
		int width = ui.px(240);
		int height = 2 * inset + Math.max(1, hidden.size()) * row;
		int y = bottom - height;
		ui.surface(x, y, width, height, ui.px(8));
		ui.onClick(x, y, width, height, () -> { });
		UiFont font = ui.font(Face.MEDIUM, 13);
		if (hidden.isEmpty()) {
			font.drawCentered(ui.renderer(), "Todos los elementos están en el HUD", x + ui.px(12), y + inset, row,
				Theme.MUTED_FOREGROUND);
			return;
		}
		int top = y + inset;
		for (ModuleHudElement element : hidden) {
			boolean hover = Ui.inside(mouseX, mouseY, x + inset, top, width - 2 * inset, row);
			if (hover) {
				ui.renderer().roundRect(x + inset, top, width - 2 * inset, row, ui.px(5), Theme.SECONDARY);
			}
			int iconSize = ui.px(14);
			ui.icon(Icon.PLUS, x + ui.px(12), top + (row - iconSize) / 2, iconSize, Theme.MUTED_FOREGROUND);
			font.drawCentered(ui.renderer(), element.element().name(), x + ui.px(34), top, row, Theme.FOREGROUND);
			ui.onClick(x + inset, top, width - 2 * inset, row, () -> screen.add(element));
			top += row;
		}
	}
}
