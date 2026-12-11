package me.hazch.pvpclient.waypoints.screen;

import java.util.List;
import java.util.Optional;

import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFonts.Face;
import me.hazch.pvpclient.gui.screen.TextInput;
import me.hazch.pvpclient.waypoints.ServerWaypoint;
import me.hazch.pvpclient.waypoints.ServerWaypoints;
import me.hazch.pvpclient.waypoints.TextEntry;
import me.hazch.pvpclient.waypoints.Waypoint;
import me.hazch.pvpclient.waypoints.WaypointBook;
import me.hazch.pvpclient.waypoints.WaypointContext;
import me.hazch.pvpclient.waypoints.WaypointSession;
import me.hazch.pvpclient.waypoints.WaypointText;
import me.hazch.pvpclient.waypoints.WaypointsTexts;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Mouse;

/** The player's waypoints: switch and edit profiles, and show, rename, recolour or delete each waypoint. */
public final class WaypointsScreen extends Screen {

	private static final int KEY_ESCAPE = 1;
	private static final int KEY_BACKSPACE = 14;
	private static final int KEY_RETURN = 28;
	private static final int KEY_KEYPAD_ENTER = 156;
	private static final int LEFT_BUTTON = 0;

	private static final int PANEL_WIDTH = 640;
	private static final int PANEL_HEIGHT = 520;
	private static final int SCREEN_MARGIN = 32;
	private static final int PADDING = 20;
	private static final int PANEL_RADIUS = 10;
	private static final int HEADER = 64;
	private static final int PROFILE_BAR = 48;
	private static final int FOOTER = 60;
	private static final int ROW = 46;
	private static final int BUTTON = 28;
	private static final int GAP = 6;
	private static final int SWATCH = 14;

	private enum Editing {
		NEW_PROFILE, RENAME_PROFILE, RENAME_WAYPOINT
	}

	/** A name being typed and what it is for; {@code index} is the waypoint when renaming one. */
	private record Edit(Editing kind, int index, TextEntry entry) {
		Edit with(TextEntry next) {
			return new Edit(kind, index, next);
		}
	}

	/** A delete button that was pressed once and needs a second press. */
	private static final String PROFILE_DELETE = "profile";

	private final int closeKey;
	private final ScreenWidgets ui = new ScreenWidgets();
	private final TextInput typing = new TextInput();
	private Edit edit;
	private String armed;
	private String notice = "";
	private int firstRow;
	private int visibleRows = 1;

	/** @param closeKey the key that opened the screen, which also closes it */
	public WaypointsScreen(int closeKey) {
		this.closeKey = closeKey;
	}

	@Override
	public void init() {
		typing.start();
	}

	@Override
	public void removed() {
		typing.stop();
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		ui.begin(minecraft.width, minecraft.height, Mouse.getX(), minecraft.height - Mouse.getY() - 1);
		ui.renderer.rect(0, 0, minecraft.width, minecraft.height, Theme.SCRIM);
		int width = Math.min(ui.px(PANEL_WIDTH), minecraft.width - ui.px(SCREEN_MARGIN));
		int height = Math.min(ui.px(PANEL_HEIGHT), minecraft.height - ui.px(SCREEN_MARGIN));
		int x = (minecraft.width - width) / 2;
		int y = (minecraft.height - height) / 2;
		ui.renderer.roundRect(x, y, width, height, ui.px(PANEL_RADIUS), ui.hairline(), Theme.BORDER, Theme.BACKGROUND);

		Optional<String> context = WaypointSession.context(minecraft);
		header(x, y, width, context.map(WaypointContext::label).orElseGet(WaypointsTexts.CANNOT_SAVE_HERE::get));
		if (context.isPresent()) {
			WaypointBook book = WaypointSession.book(minecraft);
			profileBar(book, x, y + ui.px(HEADER), width);
			int listTop = y + ui.px(HEADER + PROFILE_BAR);
			list(book, x, listTop, width, y + height - ui.px(FOOTER) - listTop);
		}
		footer(context.isPresent(), x, y + height - ui.px(FOOTER), width);
		ui.end();
	}

	private void header(int x, int y, int width, String subtitle) {
		int left = x + ui.px(PADDING);
		ui.font(Face.SEMIBOLD, 18).draw(ui.renderer, WaypointsTexts.TITLE.get(), left, y + ui.px(14), Theme.FOREGROUND);
		ui.font(Face.REGULAR, 12).draw(ui.renderer, subtitle, left, y + ui.px(40), Theme.MUTED_FOREGROUND);
		WaypointSession.serverLink().ifPresent(link -> link.label(minecraft).ifPresent(label ->
			rightButton(label, x + width - ui.px(PADDING), y + (ui.px(HEADER) - ui.px(BUTTON)) / 2,
				ScreenWidgets.Style.OUTLINE, () -> {
					armed = null;
					notice = link.press(minecraft);
				})));
	}

	private void profileBar(WaypointBook book, int x, int y, int width) {
		ui.renderer.rect(x, y, width, ui.hairline(), Theme.BORDER);
		int height = ui.px(BUTTON);
		int top = y + (ui.px(PROFILE_BAR) - height) / 2;
		int left = x + ui.px(PADDING);
		left += ui.button("‹", left, top, height, ScreenWidgets.Style.OUTLINE, () -> apply(book.cycle(-1))) + ui.px(GAP);
		left += ui.button("›", left, top, height, ScreenWidgets.Style.OUTLINE, () -> apply(book.cycle(1))) + ui.px(GAP);
		List<String> names = book.profileNames();
		String label = book.active() + "  " + (names.indexOf(book.active()) + 1) + "/" + names.size();
		ui.font(Face.MEDIUM, 13).drawCentered(ui.renderer, label, left + ui.px(GAP), top, height, Theme.FOREGROUND);

		int right = x + width - ui.px(PADDING);
		if (names.size() > 1) {
			boolean confirm = PROFILE_DELETE.equals(armed);
			String delete = confirm ? WaypointsTexts.CONFIRM_DELETE_PROFILE.get() : WaypointsTexts.DELETE_PROFILE.get();
			right = rightButton(delete, right, top,
				confirm ? ScreenWidgets.Style.DANGER : ScreenWidgets.Style.GHOST, () -> {
					if (confirm) {
						apply(book.deleteActive());
					} else {
						arm(PROFILE_DELETE);
					}
				});
		}
		right = rightButton(WaypointsTexts.RENAME.get(), right, top, ScreenWidgets.Style.GHOST,
			() -> startEdit(Editing.RENAME_PROFILE, -1, book.active(), WaypointBook.MAX_PROFILE_NAME));
		rightButton(WaypointsTexts.NEW_PROFILE.get(), right, top, ScreenWidgets.Style.OUTLINE,
			() -> startEdit(Editing.NEW_PROFILE, -1, "", WaypointBook.MAX_PROFILE_NAME));
	}

	private void list(WaypointBook book, int x, int y, int width, int height) {
		ui.renderer.rect(x, y, width, ui.hairline(), Theme.BORDER);
		List<ServerWaypoint> fromServer = WaypointSession.server().all();
		int own = book.waypoints().size();
		int total = own + fromServer.size();
		int rowHeight = ui.px(ROW);
		visibleRows = Math.max(1, height / rowHeight);
		firstRow = Math.max(0, Math.min(firstRow, total - visibleRows));
		if (total == 0) {
			ui.font(Face.REGULAR, 13).draw(ui.renderer, WaypointsTexts.EMPTY_PROFILE.get(), x + ui.px(PADDING),
				y + ui.px(PADDING), Theme.MUTED_FOREGROUND);
			return;
		}
		for (int row = 0; row < visibleRows && firstRow + row < total; row++) {
			int index = firstRow + row;
			if (index < own) {
				row(book, index, x, y + row * rowHeight, width, rowHeight);
			} else {
				serverRow(fromServer.get(index - own), x, y + row * rowHeight, width, rowHeight);
			}
		}
	}

	/** One of the server's: the player can only hide it, or delete it when the server allows. */
	private void serverRow(ServerWaypoint waypoint, int x, int y, int width, int height) {
		ServerWaypoints server = WaypointSession.server();
		String where = waypoint.x() + " " + waypoint.y() + " " + waypoint.z() + "  ·  " + waypoint.world()
			+ "  ·  " + WaypointsTexts.FROM_SERVER.get()
			+ (waypoint.hidden() ? "  ·  " + WaypointsTexts.HIDDEN.get() : "");
		rowText(waypoint.name(), where, waypoint.rgb(), !waypoint.hidden(), x, y, height);
		int top = y + (height - ui.px(BUTTON)) / 2;
		int right = x + width - ui.px(PADDING);
		if (!waypoint.preventRemoval()) {
			right = rightButton(WaypointsTexts.DELETE.get(), right, top, ScreenWidgets.Style.GHOST, () -> {
				armed = null;
				server.dismiss(waypoint.name());
			});
		}
		String visibility = waypoint.hidden() ? WaypointsTexts.SHOW.get() : WaypointsTexts.HIDE.get();
		rightButton(visibility, right, top, ScreenWidgets.Style.GHOST, () -> {
			armed = null;
			server.setHidden(waypoint.name(), !waypoint.hidden());
		});
		rowLine(x, y, width, height);
	}

	/** The colour dot, the name and the line under it. */
	private void rowText(String name, String detail, int rgb, boolean isShown, int x, int y, int height) {
		int swatch = ui.px(SWATCH);
		int left = x + ui.px(PADDING);
		ui.renderer.roundRect(left, y + (height - swatch) / 2, swatch, swatch, swatch / 2.0F, 0xFF000000 | rgb);
		int textLeft = left + swatch + ui.px(14);
		ui.font(Face.MEDIUM, 13).draw(ui.renderer, name, textLeft, y + ui.px(8),
			isShown ? Theme.FOREGROUND : Theme.MUTED_FOREGROUND);
		ui.font(Face.MONO, 11).draw(ui.renderer, detail, textLeft, y + ui.px(26), Theme.MUTED_FOREGROUND);
	}

	private void rowLine(int x, int y, int width, int height) {
		ui.renderer.rect(x + ui.px(PADDING), y + height - ui.hairline(), width - 2 * ui.px(PADDING), ui.hairline(),
			Theme.BORDER);
	}

	private void row(WaypointBook book, int index, int x, int y, int width, int height) {
		Waypoint waypoint = book.waypoints().get(index);
		String where = waypoint.x() + " " + waypoint.y() + " " + waypoint.z() + "  ·  " + dimensionName(waypoint.dimension())
			+ (waypoint.visible() ? "" : "  ·  " + WaypointsTexts.HIDDEN.get());
		rowText(waypoint.name(), where, waypoint.rgb(), waypoint.visible(), x, y, height);
		// Pressing the dot gives the waypoint the next colour.
		int target = ui.px(SWATCH + 2 * GAP);
		ui.onClick(x + ui.px(PADDING - GAP), y + (height - target) / 2, target, target,
			() -> apply(book.replace(index, waypoint.recolored(WaypointBook.colorAfter(waypoint.rgb())))));

		int top = y + (height - ui.px(BUTTON)) / 2;
		String key = "waypoint:" + index;
		boolean confirm = key.equals(armed);
		String delete = confirm ? WaypointsTexts.CONFIRM_DELETE.get() : WaypointsTexts.DELETE.get();
		int right = rightButton(delete, x + width - ui.px(PADDING), top,
			confirm ? ScreenWidgets.Style.DANGER : ScreenWidgets.Style.GHOST, () -> {
				if (confirm) {
					apply(book.remove(index));
				} else {
					arm(key);
				}
			});
		right = rightButton(WaypointsTexts.RENAME.get(), right, top, ScreenWidgets.Style.GHOST,
			() -> startEdit(Editing.RENAME_WAYPOINT, index, waypoint.name(), Waypoint.MAX_NAME));
		rightButton(waypoint.visible() ? WaypointsTexts.HIDE.get() : WaypointsTexts.SHOW.get(), right, top,
			ScreenWidgets.Style.GHOST,
			() -> apply(book.replace(index, waypoint.shown(!waypoint.visible()))));
		rowLine(x, y, width, height);
	}

	private void footer(boolean canEdit, int x, int y, int width) {
		ui.renderer.rect(x, y, width, ui.hairline(), Theme.BORDER);
		int height = ui.px(BUTTON);
		int top = y + (ui.px(FOOTER) - height) / 2;
		int left = x + ui.px(PADDING);
		int right = rightButton(WaypointsTexts.CLOSE.get(), x + width - ui.px(PADDING), top,
			ScreenWidgets.Style.OUTLINE,
			this::close);
		if (edit != null) {
			int fieldWidth = right - left;
			ui.renderer.roundRect(left, top, fieldWidth, height, ui.px(6), ui.hairline(), Theme.RING, Theme.MUTED);
			boolean empty = edit.entry().text().isEmpty();
			String shown = empty ? WaypointsTexts.NAME_HINT.get() : edit.entry().text() + "|";
			ui.font(Face.REGULAR, 13).drawCentered(ui.renderer, shown, left + ui.px(10), top, height,
				empty ? Theme.MUTED_FOREGROUND : Theme.FOREGROUND);
			return;
		}
		if (canEdit) {
			left += ui.button(WaypointsTexts.ADD_HERE.get(), left, top, height, ScreenWidgets.Style.PRIMARY, () -> {
				armed = null;
				notice = WaypointSession.addHere(minecraft);
			}) + ui.px(PADDING / 2);
		}
		ui.font(Face.REGULAR, 12).drawCentered(ui.renderer, notice, left, top, height, Theme.MUTED_FOREGROUND);
	}

	/** A button that ends at {@code right}; returns where the next one to its left ends. */
	private int rightButton(String label, int right, int top, ScreenWidgets.Style style, Runnable action) {
		int left = right - ui.buttonWidth(label);
		ui.button(label, left, top, ui.px(BUTTON), style, action);
		return left - ui.px(GAP);
	}

	private void arm(String key) {
		armed = key;
	}

	private void startEdit(Editing kind, int index, String text, int maxLength) {
		armed = null;
		notice = "";
		edit = new Edit(kind, index, TextEntry.of(text, maxLength));
	}

	/** Takes over a changed book and saves it; a change the book refused arrives as the same one. */
	private void apply(WaypointBook next) {
		armed = null;
		notice = "";
		if (next != WaypointSession.book(minecraft) && !WaypointSession.update(minecraft, next)) {
			notice = WaypointsTexts.NOT_SAVED.get();
		}
	}

	private void commitEdit() {
		WaypointBook book = WaypointSession.book(minecraft);
		Edit done = edit;
		edit = null;
		String text = done.entry().text();
		WaypointBook next = switch (done.kind()) {
			case NEW_PROFILE -> book.createProfile(text);
			case RENAME_PROFILE -> book.renameActive(text);
			case RENAME_WAYPOINT -> renamed(book, done.index(), text);
		};
		boolean unchanged = next == book;
		apply(next);
		if (unchanged && done.kind() != Editing.RENAME_WAYPOINT) {
			notice = WaypointsTexts.BAD_PROFILE_NAME.get();
		}
	}

	private static WaypointBook renamed(WaypointBook book, int index, String text) {
		String name = WaypointText.clean(text, Waypoint.MAX_NAME);
		if (name.isEmpty() || index >= book.waypoints().size()) {
			return book;
		}
		return book.replace(index, book.waypoints().get(index).renamed(name));
	}

	private static String dimensionName(int dimension) {
		return switch (dimension) {
			case 0 -> WaypointsTexts.OVERWORLD.get();
			case -1 -> WaypointsTexts.NETHER.get();
			case 1 -> WaypointsTexts.END.get();
			default -> WaypointsTexts.OTHER_DIMENSION.format(dimension);
		};
	}

	@Override
	public void handleMouse() {
		int wheel = Mouse.getEventDWheel();
		if (wheel != 0) {
			// Clamped to the list's size when it is drawn.
			firstRow = Math.max(0, firstRow - Integer.signum(wheel));
			armed = null;
		}
		if (Mouse.getEventButtonState() && Mouse.getEventButton() == LEFT_BUTTON) {
			ui.press(Mouse.getEventX(), minecraft.height - Mouse.getEventY() - 1);
		}
	}

	@Override
	protected void keyPressed(char chr, int key) {
		if (edit == null) {
			if (key == KEY_ESCAPE || key == closeKey) {
				close();
			}
			return;
		}
		if (key == KEY_ESCAPE) {
			edit = null;
		} else if (key == KEY_RETURN || key == KEY_KEYPAD_ENTER) {
			commitEdit();
		} else if (key == KEY_BACKSPACE) {
			edit = edit.with(edit.entry().erase());
		} else {
			edit = edit.with(edit.entry().type(chr));
		}
	}

	@Override
	public boolean shouldPauseGame() {
		return false;
	}

	private void close() {
		minecraft.openScreen(null);
	}
}
