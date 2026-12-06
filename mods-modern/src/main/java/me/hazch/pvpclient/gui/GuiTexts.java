package me.hazch.pvpclient.gui;

import me.hazch.pvpclient.core.lang.LangText;

/**
 * The texts of the module screen, the HUD editor and profiles; keys under {@code text.gui}. Where the text is the
 * same as in the 1.8.9 client, so is the key.
 */
public final class GuiTexts {

	// Module screen
	public static final LangText MODULES_TITLE = LangText.of("text.gui.modules.title", "Módulos de Orbit");
	public static final LangText SEARCH = LangText.of("text.gui.modules.search", "Buscar…");
	public static final LangText ALL = LangText.of("text.gui.modules.all", "Todos");
	public static final LangText ADVANTAGE = LangText.of("text.gui.modules.advantage", "Ventaja");
	public static final LangText EDIT_HUD = LangText.of("text.gui.modules.editHud", "Editar HUD");
	public static final LangText EMPTY_CATEGORY = LangText.of("text.gui.modules.emptyCategory",
		"No hay módulos en esta categoría.");
	public static final LangText NO_MATCH = LangText.of("text.gui.modules.noMatch",
		"Ningún módulo coincide con «{0}».");
	public static final LangText MOVE_IN_HUD = LangText.of("text.gui.modules.moveInHud", "Mover en el HUD");

	// Buttons shared by the dialogs
	public static final LangText DONE = LangText.of("text.gui.button.done", "Listo");
	public static final LangText RESET = LangText.of("text.gui.button.reset", "Restablecer");
	public static final LangText CANCEL = LangText.of("text.gui.button.cancel", "Cancelar");

	// Settings panels
	public static final LangText GENERAL = LangText.of("text.gui.settings.general", "General");
	public static final LangText KEYS = LangText.of("text.gui.settings.keys", "Teclas");
	public static final LangText SIZE = LangText.of("text.gui.settings.size", "Tamaño");
	public static final LangText PRESS_A_KEY = LangText.of("text.gui.settings.pressKey", "Pulsa una tecla…");
	public static final LangText KEY_HINT_REQUIRED = LangText.of("text.gui.settings.keyHintRequired",
		"Esc cancela. El clic derecho y los laterales también sirven.");
	public static final LangText KEY_HINT = LangText.of("text.gui.settings.keyHint",
		"Esc cancela y Supr la deja sin tecla. El clic derecho y los laterales también sirven.");
	/** Not 1.8.9's keyConflict: here every binding on a key still works, they only get in each other's way. */
	public static final LangText KEY_SHARED = LangText.of("text.gui.settings.keyShared",
		"Repetida con {0}: pueden estorbarse.");

	// Rainbow note
	public static final LangText RAINBOW_GLOBAL = LangText.of("text.gui.rainbow.global",
		"Estos ajustes valen para todos los elementos en Global.");
	public static final LangText RAINBOW_ALONE = LangText.of("text.gui.rainbow.alone",
		"Pon otro elemento en {0} para sincronizarlos.");
	public static final LangText RAINBOW_SYNCED = LangText.of("text.gui.rainbow.synced", "Sincronizado con: {0}.");

	// HUD editor
	public static final LangText HUD_TITLE = LangText.of("text.gui.hud.title", "Editor del HUD de Orbit");
	public static final LangText DRAG_HINT = LangText.of("text.gui.hud.dragHint",
		"Ctrl: sin imán · Shift: un solo eje · Flechas: 1 px");
	public static final LangText IDLE_HINT = LangText.of("text.gui.hud.idleHint",
		"Arrastra para mover · Esquinas o rueda: tamaño · Clic derecho: ajustes");
	public static final LangText NO_ELEMENTS = LangText.of("text.gui.hud.noElements",
		"Orbit todavía no tiene elementos de HUD.");
	public static final LangText EMPTY_HUD = LangText.of("text.gui.hud.empty",
		"El HUD está vacío. Usa «Añadir elemento».");
	public static final LangText CENTER = LangText.of("text.gui.hud.center", "Centrar");
	public static final LangText HIDE = LangText.of("text.gui.hud.hide", "Ocultar");
	public static final LangText MODULES = LangText.of("text.gui.hud.modules", "Módulos");
	public static final LangText SNAP = LangText.of("text.gui.hud.snap", "Imán a guías");
	public static final LangText ADD_ELEMENT = LangText.of("text.gui.hud.addElement", "Añadir elemento");
	public static final LangText FINISHED = LangText.of("text.gui.hud.finished", "Hecho");
	public static final LangText ALL_SHOWN = LangText.of("text.gui.hud.allShown",
		"Todos los elementos están en el HUD");

	// Anchors, for the position readout
	public static final LangText TOP_LEFT = LangText.of("text.gui.anchor.topLeft", "Arriba izq.");
	public static final LangText TOP_CENTER = LangText.of("text.gui.anchor.topCenter", "Arriba");
	public static final LangText TOP_RIGHT = LangText.of("text.gui.anchor.topRight", "Arriba der.");
	public static final LangText MIDDLE_LEFT = LangText.of("text.gui.anchor.middleLeft", "Izquierda");
	public static final LangText MIDDLE_CENTER = LangText.of("text.gui.anchor.center", "Centro");
	public static final LangText MIDDLE_RIGHT = LangText.of("text.gui.anchor.middleRight", "Derecha");
	public static final LangText BOTTOM_LEFT = LangText.of("text.gui.anchor.bottomLeft", "Abajo izq.");
	public static final LangText BOTTOM_CENTER = LangText.of("text.gui.anchor.bottomCenter", "Abajo");
	public static final LangText BOTTOM_RIGHT = LangText.of("text.gui.anchor.bottomRight", "Abajo der.");

	// Categories
	public static final LangText PERFORMANCE = LangText.of("category.performance", "Rendimiento");
	public static final LangText PVP = LangText.of("category.pvp", "PvP");
	public static final LangText VISUAL = LangText.of("category.visual", "Visual");
	public static final LangText HUD = LangText.of("category.hud", "HUD");
	public static final LangText NETWORK = LangText.of("category.network", "Red");
	public static final LangText OTHER = LangText.of("category.other", "Otros");

	// Profiles
	public static final LangText PROFILES = LangText.of("text.gui.profiles.title", "Perfiles");
	public static final LangText PROFILES_DESCRIPTION = LangText.of("text.gui.profiles.description",
		"Cada perfil guarda sus módulos, ajustes y HUD. Lo que cambias se guarda en el activo.");
	public static final LangText PROFILES_UNAVAILABLE = LangText.of("text.gui.profiles.unavailable",
		"No disponibles: algún archivo de ajustes es de una versión más nueva de Orbit.");
	public static final LangText NEW_PROFILE = LangText.of("text.gui.profiles.new", "Nuevo perfil");
	public static final LangText CREATE = LangText.of("text.gui.profiles.create", "Crear");
	public static final LangText SAVE = LangText.of("text.gui.profiles.save", "Guardar");
	public static final LangText DELETE = LangText.of("text.gui.profiles.delete", "Borrar");
	public static final LangText DELETE_QUESTION = LangText.of("text.gui.profiles.deleteQuestion", "¿Borrar «{0}»?");
	public static final LangText NOT_SAVED = LangText.of("text.gui.profiles.notSaved",
		"No se pudo guardar el cambio. Mira el registro del juego.");
	public static final LangText NAME_EMPTY = LangText.of("text.gui.profiles.nameEmpty", "Escribe un nombre.");
	public static final LangText NAME_TOO_LONG = LangText.of("text.gui.profiles.nameTooLong", "Máximo {0} caracteres.");
	public static final LangText NAME_INVALID = LangText.of("text.gui.profiles.nameInvalid",
		"Ese nombre tiene caracteres no permitidos.");
	public static final LangText NAME_TAKEN = LangText.of("text.gui.profiles.nameTaken",
		"Ya hay un perfil con ese nombre.");

	private GuiTexts() {
	}
}
