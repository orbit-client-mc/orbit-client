package me.hazch.pvpclient.gui.screen;

import java.util.List;
import java.util.Objects;

import me.hazch.pvpclient.core.profile.ProfileNames;
import me.hazch.pvpclient.core.profile.ProfileStore;
import me.hazch.pvpclient.gui.GuiTexts;

/**
 * What the profiles sheet is doing: listing them, typing a name (a new profile or a rename) or asking before a
 * delete. Input and state here, drawing in {@code ProfilesSheet}.
 *
 * <p>A name that is offered starts selected, so that typing replaces it and Backspace clears it.
 */
public final class ProfilesPanel {

	/** The game's own codes of the keys the sheet answers to; they differ between versions. */
	public record Keys(int escape, int enter, int numpadEnter, int backspace) {
	}

	public enum Mode {
		LIST, CREATE, RENAME, DELETE
	}

	private final ProfileStore store;
	private final Keys keys;
	private Mode mode = Mode.LIST;
	private String target;
	private String draft = "";
	private boolean isDraftSelected;
	private String error;

	public ProfilesPanel(ProfileStore store, Keys keys) {
		this.store = Objects.requireNonNull(store, "store");
		this.keys = Objects.requireNonNull(keys, "keys");
	}

	public List<String> names() {
		return store.names();
	}

	public String active() {
		return store.active();
	}

	public boolean isAvailable() {
		return store.isAvailable();
	}

	public boolean canCreate() {
		return store.canCreate();
	}

	public boolean canDelete() {
		return store.canDelete();
	}

	public Mode mode() {
		return mode;
	}

	/** The profile being renamed or about to be deleted, or null. */
	public String target() {
		return target;
	}

	public String draft() {
		return draft;
	}

	public boolean isDraftSelected() {
		return isDraftSelected;
	}

	/** What went wrong with the last thing tried, or null. */
	public String error() {
		return error;
	}

	public void select(String name) {
		list();
		if (!name.equals(store.active()) && !store.switchTo(name)) {
			error = GuiTexts.NOT_SAVED.get();
		}
	}

	public void startCreate() {
		if (store.canCreate()) {
			edit(Mode.CREATE, null, store.suggestedName());
		}
	}

	public void startRename(String name) {
		if (store.isAvailable()) {
			edit(Mode.RENAME, name, name);
		}
	}

	public void askDelete(String name) {
		if (store.canDelete()) {
			list();
			mode = Mode.DELETE;
			target = name;
		}
	}

	/** Back to the list, giving up whatever was being typed or asked. */
	public void cancel() {
		list();
	}

	/** Does what the current mode asks to confirm. A name that cannot be used stays to be corrected. */
	public void confirm() {
		switch (mode) {
			case CREATE -> submitName(null);
			case RENAME -> submitName(target);
			case DELETE -> {
				String name = target;
				list();
				if (!store.delete(name)) {
					error = GuiTexts.NOT_SAVED.get();
				}
			}
			case LIST -> { }
		}
	}

	/**
	 * @param closeKey the key that opened the module screen, or -1. It does nothing while a name is typed, since it
	 *                 may be Shift
	 * @return false when the sheet should close
	 */
	public boolean keyPressed(char chr, int key, int closeKey) {
		if (key == keys.escape()) {
			if (mode == Mode.LIST) {
				return false;
			}
			list();
			return true;
		}
		if (key == keys.enter() || key == keys.numpadEnter()) {
			confirm();
			return true;
		}
		if (mode == Mode.CREATE || mode == Mode.RENAME) {
			type(chr, key);
			return true;
		}
		return key != closeKey;
	}

	private void type(char chr, int key) {
		if (key == keys.backspace()) {
			draft = isDraftSelected || draft.isEmpty() ? "" : draft.substring(0, draft.length() - 1);
		} else if (chr >= ' ' && !Character.isISOControl(chr) && chr != '§') {
			String before = isDraftSelected ? "" : draft;
			if (before.length() >= ProfileNames.MAX_LENGTH) {
				return;
			}
			draft = before + chr;
		} else {
			return;
		}
		isDraftSelected = false;
		error = null;
	}

	private void submitName(String renaming) {
		var problem = store.problem(draft, renaming);
		if (problem.isPresent()) {
			error = message(problem.get());
			return;
		}
		boolean isSaved = renaming == null ? store.create(draft) : store.rename(renaming, draft);
		list();
		if (!isSaved) {
			error = GuiTexts.NOT_SAVED.get();
		}
	}

	private void edit(Mode next, String name, String offered) {
		list();
		mode = next;
		target = name;
		draft = offered;
		isDraftSelected = true;
	}

	private void list() {
		mode = Mode.LIST;
		target = null;
		draft = "";
		isDraftSelected = false;
		error = null;
	}

	private static String message(ProfileNames.Problem problem) {
		return switch (problem) {
			case EMPTY -> GuiTexts.NAME_EMPTY.get();
			case TOO_LONG -> GuiTexts.NAME_TOO_LONG.format(ProfileNames.MAX_LENGTH);
			case INVALID -> GuiTexts.NAME_INVALID.get();
			case TAKEN -> GuiTexts.NAME_TAKEN.get();
		};
	}
}
