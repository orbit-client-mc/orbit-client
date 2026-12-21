package me.hazch.pvpclient.core.font;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the font browser, the same in every client; keys under {@code text.gui.fonts}. */
public final class FontTexts {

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

	private FontTexts() {
	}

	/** The name of a filter: one of {@link FontListing#CATEGORIES}, null for all, or the catalog's own word. */
	public static String category(String category) {
		if (category == null) {
			return FONT_ALL.get();
		}
		return switch (category) {
			case "sans-serif" -> FONT_SANS_SERIF.get();
			case "serif" -> FONT_SERIF.get();
			case "monospace" -> FONT_MONOSPACE.get();
			case "display" -> FONT_DISPLAY.get();
			case "handwriting" -> FONT_HANDWRITING.get();
			default -> category;
		};
	}

	/** Why a font could not be installed; a download failure when the reason is not known. */
	public static String problem(FontCatalog.Problem problem) {
		if (problem == null) {
			return FONT_DOWNLOAD_FAILED.get();
		}
		return switch (problem) {
			case DOWNLOAD -> FONT_DOWNLOAD_FAILED.get();
			case TOO_BIG -> FONT_TOO_BIG.get();
			case UNUSABLE -> FONT_UNUSABLE.get();
			case MISSING -> FONT_MISSING.get();
		};
	}
}
