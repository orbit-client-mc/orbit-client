package me.hazch.pvpclient.gui;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the screens that only the 1.8.9 client has, or words its own way; the rest are in {@link GuiTexts}. */
public final class GameGuiTexts {

	public static final LangText KEY_CONFLICT = LangText.of("text.gui.settings.keyConflict",
		"Repetida con {0}: en 1.8 solo una de ellas funciona.");
	public static final LangText KEY_MODULES = LangText.of("text.gui.key.modules", "Módulos");
	public static final LangText SERVER_LIST = LangText.of("text.gui.menu.serverList", "Lista de servidores");

	// Font browser
	public static final LangText BROWSE_FONTS = LangText.of("text.gui.fonts.browse", "Examinar");
	public static final LangText FONTS_TITLE = LangText.of("text.gui.fonts.title", "Fuentes");
	public static final LangText FONTS_DESCRIPTION = LangText.of("text.gui.fonts.description",
		"Fuentes de Fontsource. Se bajan de internet al instalarlas.");
	public static final LangText FONTS_LOADING = LangText.of("text.gui.fonts.loading", "Cargando la lista…");
	public static final LangText FONTS_FAILED = LangText.of("text.gui.fonts.failed",
		"No se pudo cargar la lista. Revisa tu conexión.");
	public static final LangText FONTS_NO_MATCH = LangText.of("text.gui.fonts.noMatch", "Ninguna fuente coincide.");
	public static final LangText FONTS_SEARCH = LangText.of("text.gui.fonts.search", "Buscar fuente…");
	public static final LangText FONTS_PAGE = LangText.of("text.gui.fonts.page", "{0} de {1}");
	public static final LangText FONTS_PREVIOUS = LangText.of("text.gui.fonts.previous", "Anterior");
	public static final LangText FONTS_NEXT = LangText.of("text.gui.fonts.next", "Siguiente");
	public static final LangText FONT_INSTALL = LangText.of("text.gui.fonts.install", "Instalar");
	public static final LangText FONT_USE = LangText.of("text.gui.fonts.use", "Usar");
	public static final LangText FONT_IN_USE = LangText.of("text.gui.fonts.inUse", "En uso");
	public static final LangText FONT_DOWNLOADING = LangText.of("text.gui.fonts.downloading", "Bajando…");
	public static final LangText FONT_RETRY = LangText.of("text.gui.fonts.retry", "Reintentar");
	public static final LangText FONT_DOWNLOAD_FAILED = LangText.of("text.gui.fonts.downloadFailed",
		"No se pudo bajar. Revisa tu conexión.");
	public static final LangText FONT_TOO_BIG = LangText.of("text.gui.fonts.tooBig", "El archivo es demasiado grande.");
	public static final LangText FONT_UNUSABLE = LangText.of("text.gui.fonts.unusable", "Esta fuente no sirve para el juego.");
	public static final LangText FONT_MISSING = LangText.of("text.gui.fonts.missing",
		"Esta fuente no tiene archivo para bajar.");
	public static final LangText FONT_ALL = LangText.of("text.gui.fonts.all", "Todas");
	public static final LangText FONT_SANS_SERIF = LangText.of("text.gui.fonts.sansSerif", "Sans");
	public static final LangText FONT_SERIF = LangText.of("text.gui.fonts.serif", "Serif");
	public static final LangText FONT_MONOSPACE = LangText.of("text.gui.fonts.monospace", "Mono");
	public static final LangText FONT_DISPLAY = LangText.of("text.gui.fonts.display", "Display");
	public static final LangText FONT_HANDWRITING = LangText.of("text.gui.fonts.handwriting", "Script");

	private GameGuiTexts() {
	}
}
