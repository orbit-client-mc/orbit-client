package me.hazch.pvpclient.waypoints;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the waypoint keys, messages and screen; keys under {@code text.waypoints}. */
public final class WaypointsTexts {

	// Key bindings
	public static final LangText KEY_ADD = LangText.of("text.waypoints.key.add", "Añadir waypoint");
	public static final LangText KEY_LIST = LangText.of("text.waypoints.key.list", "Waypoints");
	public static final LangText KEY_NEXT_PROFILE = LangText.of("text.waypoints.key.nextProfile",
		"Siguiente perfil de waypoints");

	// Chat
	public static final LangText ACTIVE_PROFILE = LangText.of("text.waypoints.chat.activeProfile",
		"Perfil de waypoints: {0}");

	// Adding a waypoint
	public static final LangText CANNOT_SAVE_HERE = LangText.of("text.waypoints.add.cannotSaveHere",
		"Aquí no se pueden guardar waypoints.");
	public static final LangText PROFILE_FULL = LangText.of("text.waypoints.add.profileFull",
		"El perfil «{0}» ya está lleno.");
	public static final LangText TOO_FAR = LangText.of("text.waypoints.add.tooFar",
		"Estás demasiado lejos para guardar un waypoint aquí.");
	public static final LangText ADDED = LangText.of("text.waypoints.add.added", "{0} añadido en «{1}».");
	public static final LangText ADDED_NOT_SAVED = LangText.of("text.waypoints.add.addedNotSaved",
		"{0} añadido en «{1}». No se pudo guardar.");

	// Screen
	public static final LangText TITLE = LangText.of("text.waypoints.screen.title", "Waypoints");
	public static final LangText DELETE_PROFILE = LangText.of("text.waypoints.screen.deleteProfile", "Borrar perfil");
	public static final LangText CONFIRM_DELETE_PROFILE = LangText.of("text.waypoints.screen.confirmDeleteProfile",
		"¿Borrar con sus waypoints?");
	public static final LangText RENAME = LangText.of("text.waypoints.screen.rename", "Renombrar");
	public static final LangText NEW_PROFILE = LangText.of("text.waypoints.screen.newProfile", "Nuevo perfil");
	public static final LangText EMPTY_PROFILE = LangText.of("text.waypoints.screen.emptyProfile",
		"No hay waypoints en este perfil.");
	public static final LangText FROM_SERVER = LangText.of("text.waypoints.screen.fromServer", "del servidor");
	public static final LangText HIDDEN = LangText.of("text.waypoints.screen.hidden", "oculto");
	public static final LangText DELETE = LangText.of("text.waypoints.screen.delete", "Borrar");
	public static final LangText CONFIRM_DELETE = LangText.of("text.waypoints.screen.confirmDelete", "¿Seguro?");
	public static final LangText SHOW = LangText.of("text.waypoints.screen.show", "Mostrar");
	public static final LangText HIDE = LangText.of("text.waypoints.screen.hide", "Ocultar");
	public static final LangText CLOSE = LangText.of("text.waypoints.screen.close", "Cerrar");
	public static final LangText NAME_HINT = LangText.of("text.waypoints.screen.nameHint",
		"Escribe un nombre · Enter guarda · Esc cancela");
	public static final LangText ADD_HERE = LangText.of("text.waypoints.screen.addHere", "Añadir aquí");
	public static final LangText NOT_SAVED = LangText.of("text.waypoints.screen.notSaved",
		"No se pudo guardar; el cambio puede perderse al cerrar el juego.");
	public static final LangText BAD_PROFILE_NAME = LangText.of("text.waypoints.screen.badProfileName",
		"Ese nombre no sirve, ya existe o no caben más perfiles.");

	// Dimensions
	public static final LangText OVERWORLD = LangText.of("text.waypoints.dimension.overworld", "Mundo");
	public static final LangText NETHER = LangText.of("text.waypoints.dimension.nether", "Nether");
	public static final LangText END = LangText.of("text.waypoints.dimension.end", "End");
	public static final LangText OTHER_DIMENSION = LangText.of("text.waypoints.dimension.other", "Dimensión {0}");

	private WaypointsTexts() {
	}
}
