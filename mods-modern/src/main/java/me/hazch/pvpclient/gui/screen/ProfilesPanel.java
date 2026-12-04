package me.hazch.pvpclient.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Objects;

import me.hazch.pvpclient.core.profile.ProfileNames;
import me.hazch.pvpclient.core.profile.ProfileStore;

/**
 * What the profiles sheet is doing: listing them, typing a name (a new profile or a rename) or asking before a
 * delete. Input and state here, drawing in {@link ProfilesSheet}.
 *
 * <p>A name that is offered starts selected, so that typing replaces it and Backspace clears it.
 */
final class ProfilesPanel {


	private static final String NOT_SAVED = "No se pudo guardar el cambio. Mira el registro del juego.";

	enum Mode {
		LIST, CREATE, RENAME, DELETE
	}

	private final ProfileStore store;
	private Mode mode = Mode.LIST;
	private String target;
	private String draft = "";
	private boolean isDraftSelected;
	private String error;

	ProfilesPanel(ProfileStore store) {
		this.store = Objects.requireNonNull(store, "store");
	}

	List<String> names() {
		return store.names();
	}

	String active() {
		return store.active();
	}

	boolean isAvailable() {
		return store.isAvailable();
	}

	boolean canCreate() {
		return store.canCreate();
	}

	boolean canDelete() {
		return store.canDelete();
	}

	Mode mode() {
		return mode;
	}

	/** The profile being renamed or about to be deleted, or null. */
	String target() {
		return target;
	}

	String draft() {
		return draft;
	}

	boolean isDraftSelected() {
		return isDraftSelected;
	}

	/** What went wrong with the last thing tried, or null. */
	String error() {
		return error;
	}

	void select(String name) {
		list();
		if (!name.equals(store.active()) && !store.switchTo(name)) {
			error = NOT_SAVED;
		}
	}

	void startCreate() {
		if (store.canCreate()) {
			edit(Mode.CREATE, null, store.suggestedName());
		}
	}

	void startRename(String name) {
		if (store.isAvailable()) {
			edit(Mode.RENAME, name, name);
		}
	}

	void askDelete(String name) {
		if (store.canDelete()) {
			list();
			mode = Mode.DELETE;
			target = name;
		}
	}

	/** Back to the list, giving up whatever was being typed or asked. */
	void cancel() {
		list();
	}

	/** Does what the current mode asks to confirm. A name that cannot be used stays to be corrected. */
	void confirm() {
		switch (mode) {
			case CREATE -> submitName(null);
			case RENAME -> submitName(target);
			case DELETE -> {
				String name = target;
				list();
				if (!store.delete(name)) {
					error = NOT_SAVED;
				}
			}
			case LIST -> { }
		}
	}

	/**
	 * A pressed key arrives with no character, and a typed character with key 0.
	 *
	 * @param closeKey the key that opened the module screen, or -1. It does nothing while a name is typed, since it
	 *                 may be Shift
	 * @return false when the sheet should close
	 */
	boolean keyPressed(char chr, int key, int closeKey) {
		if (key == InputConstants.KEY_ESCAPE) {
			if (mode == Mode.LIST) {
				return false;
			}
			list();
			return true;
		}
		if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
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
		if (key == InputConstants.KEY_BACKSPACE) {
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
			error = NOT_SAVED;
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
			case EMPTY -> "Escribe un nombre.";
			case TOO_LONG -> "Máximo " + ProfileNames.MAX_LENGTH + " caracteres.";
			case INVALID -> "Ese nombre tiene caracteres no permitidos.";
			case TAKEN -> "Ya hay un perfil con ese nombre.";
		};
	}
}
