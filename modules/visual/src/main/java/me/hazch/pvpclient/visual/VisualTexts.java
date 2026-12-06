package me.hazch.pvpclient.visual;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the shader pack screens and the visual key bindings; keys under {@code text.visual}. */
public final class VisualTexts {

	// Buttons shared by the shader pack screens
	public static final LangText APPLY = LangText.of("text.visual.button.apply", "Aplicar");
	public static final LangText DONE = LangText.of("text.visual.button.done", "Hecho");
	public static final LangText RESET = LangText.of("text.visual.button.reset", "Restablecer");
	public static final LangText CANCEL = LangText.of("text.visual.button.cancel", "Cancelar");
	public static final LangText BACK = LangText.of("text.visual.button.back", "Atrás");

	// Shader pack list
	public static final LangText OPEN_PACKS = LangText.of("text.visual.packs.open", "Shader packs...");
	public static final LangText PACKS_TITLE = LangText.of("text.visual.packs.title", "Shader packs");
	public static final LangText NO_PACK_ROW = LangText.of("text.visual.packs.none", "Ninguno");
	public static final LangText ROW_IN_USE = LangText.of("text.visual.packs.rowInUse", "{0} (en uso)");
	public static final LangText PACK_SETTINGS = LangText.of("text.visual.packs.settings", "Ajustes del pack...");
	public static final LangText RELOAD = LangText.of("text.visual.packs.reload", "Recargar");
	public static final LangText NO_PACK = LangText.of("text.visual.packs.noPack",
		"Sin pack: el juego se dibuja como siempre");
	public static final LangText IN_USE = LangText.of("text.visual.packs.inUse", "En uso: {0}");
	public static final LangText NOT_USABLE = LangText.of("text.visual.packs.notUsable", "No se pudo usar '{0}'");
	public static final LangText LOADS_IN_WORLD = LangText.of("text.visual.packs.loadsInWorld",
		"'{0}' se carga al entrar en un mundo");
	public static final LangText EMPTY_FOLDER = LangText.of("text.visual.packs.emptyFolder",
		"Pon los packs (.zip o carpeta) en la carpeta shaderpacks");
	public static final LangText JAVA_OPTION = LangText.of("text.visual.packs.javaOption",
		"La opción de Java -Dpvpclient.shaderpack manda al arrancar sobre esta elección");

	// Settings of one pack
	public static final LangText SETTINGS_TITLE = LangText.of("text.visual.settings.title", "Ajustes: {0}");
	public static final LangText OTHERS = LangText.of("text.visual.settings.others", "Otros ajustes");
	public static final LangText OTHERS_TOOLTIP = LangText.of("text.visual.settings.othersTooltip",
		"Ajustes que el pack no pone en ninguno de sus menús");
	public static final LangText PROFILE = LangText.of("text.visual.settings.profile", "Perfil: {0}");
	public static final LangText CUSTOM_PROFILE = LangText.of("text.visual.settings.customProfile", "Personalizado");
	public static final LangText READ_FAILED = LangText.of("text.visual.settings.readFailed",
		"No se pudo leer el pack: {0}");
	public static final LangText SAVE_FAILED = LangText.of("text.visual.settings.saveFailed",
		"No se pudieron guardar: {0}");
	public static final LangText DISCARD_ARMED = LangText.of("text.visual.settings.discardArmed",
		"Hay cambios sin aplicar: Esc otra vez los descarta");
	public static final LangText UNAPPLIED = LangText.of("text.visual.settings.unapplied", "Cambios sin aplicar");
	public static final LangText CLICK_HINT = LangText.of("text.visual.settings.clickHint",
		"Clic izq: siguiente - Clic der: anterior - Mayús+clic: valor original");
	public static final LangText NO_SETTINGS = LangText.of("text.visual.settings.empty", "No hay ajustes aquí");
	public static final LangText LOCKED = LangText.of("text.visual.settings.locked",
		"El pack lo declara de forma que no se puede cambiar");

	// Key bindings
	public static final LangText KEY_ZOOM = LangText.of("text.visual.key.zoom", "Zoom");
	public static final LangText KEY_FREELOOK = LangText.of("text.visual.key.freelook", "Freelook");

	private VisualTexts() {
	}
}
