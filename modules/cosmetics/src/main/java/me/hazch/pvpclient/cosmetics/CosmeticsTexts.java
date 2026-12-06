package me.hazch.pvpclient.cosmetics;

import me.hazch.pvpclient.core.lang.LangText;

/**
 * The texts of the cape editor, its key and button, and why a cape cannot be used; keys under
 * {@code text.cosmetics}.
 */
public final class CosmeticsTexts {

	// Key binding and the game's skin options
	public static final LangText KEY_EDIT_CAPE = LangText.of("text.cosmetics.key.editCape", "Editar capa");
	public static final LangText EDIT_CAPE_BUTTON = LangText.of("text.cosmetics.skin.editCape", "Editar capa...");

	// Chat
	public static final LangText CHAT_TAG = LangText.of("text.cosmetics.chat.tag", "Capa");
	public static final LangText CANNOT_USE_FILE = LangText.of("text.cosmetics.chat.cannotUse",
		"No se puede usar {0}: {1}.");

	// Cape editor
	public static final LangText TITLE = LangText.of("text.cosmetics.editor.title", "Tu capa");
	public static final LangText DRAG_HINT = LangText.of("text.cosmetics.editor.dragHint",
		"Arrastra para mover · rueda para el zoom");
	public static final LangText SUBTITLE_LINKED = LangText.of("text.cosmetics.editor.subtitleLinked",
		"Imagen de un enlace · solo tú la ves");
	public static final LangText SUBTITLE_FILE = LangText.of("text.cosmetics.editor.subtitleFile",
		"{0} · solo tú la ves");
	public static final LangText SUBTITLE_EMPTY = LangText.of("text.cosmetics.editor.subtitleEmpty",
		"Pega un enlace o pon una imagen en la carpeta. Solo tú la ves.");
	public static final LangText FROM_LINK = LangText.of("text.cosmetics.editor.fromLink", "Desde un enlace");
	public static final LangText DOWNLOADING = LangText.of("text.cosmetics.editor.downloading", "Descargando…");
	public static final LangText PASTE_LINK = LangText.of("text.cosmetics.editor.pasteLink", "Pegar enlace");
	public static final LangText PASTE_HINT = LangText.of("text.cosmetics.editor.pasteHint",
		"Copia el enlace y pulsa el botón (o Ctrl+V). Sitios:");
	public static final LangText SITES = LangText.of("text.cosmetics.editor.sites",
		"Tenor, Giphy, Imgur (i.imgur.com) y Pinterest (i.pinimg.com)");
	public static final LangText FRAMING = LangText.of("text.cosmetics.editor.framing", "Encuadre · zoom {0} %");
	public static final LangText FILL = LangText.of("text.cosmetics.editor.fill", "Rellenar");
	public static final LangText WHOLE = LangText.of("text.cosmetics.editor.whole", "Ver entera");
	public static final LangText BACKGROUND_HINT = LangText.of("text.cosmetics.editor.backgroundHint",
		"Fondo de lo que la imagen no cubra");
	public static final LangText FILES = LangText.of("text.cosmetics.editor.files", "Archivos");
	public static final LangText OPEN_FOLDER = LangText.of("text.cosmetics.editor.openFolder", "Abrir carpeta");
	public static final LangText REMOVE_LINKED = LangText.of("text.cosmetics.editor.removeLinked",
		"Quitar la del enlace");
	public static final LangText CLOSE = LangText.of("text.cosmetics.editor.close", "Cerrar");
	public static final LangText TURN_ON = LangText.of("text.cosmetics.editor.turnOn", "Activar");
	public static final LangText CAPE_OFF = LangText.of("text.cosmetics.editor.capeOff",
		"La capa personalizada está desactivada.");
	public static final LangText SKIN_CAPE_OFF = LangText.of("text.cosmetics.editor.skinCapeOff",
		"La opción de skin «Capa» está desactivada.");
	public static final LangText CANNOT_USE_AS_CAPE = LangText.of("text.cosmetics.editor.cannotUse",
		"No se puede usar como capa: {0}.");
	public static final LangText LOOK_WITH_F5 = LangText.of("text.cosmetics.editor.lookWithF5",
		"Dentro de un mundo, mírala con F5.");
	public static final LangText REMOVE_FAILED = LangText.of("text.cosmetics.editor.removeFailed",
		"No se pudo borrar la imagen del enlace.");
	public static final LangText OPEN_FAILED = LangText.of("text.cosmetics.editor.openFailed",
		"No se pudo abrir. Está en config/pvpclient-capes.");

	// Preview
	public static final LangText PREVIEW_CANNOT_USE = LangText.of("text.cosmetics.preview.cannotUse",
		"No se puede usar: {0}");
	public static final LangText PREVIEW_UNREADABLE = LangText.of("text.cosmetics.preview.unreadable",
		"No se puede leer la imagen");
	public static final LangText PREVIEW_LOADING = LangText.of("text.cosmetics.preview.loading", "Cargando…");
	public static final LangText PREVIEW_EMPTY = LangText.of("text.cosmetics.preview.empty", "Sin imagen");

	// Downloading a link
	public static final LangText DOWNLOADED = LangText.of("text.cosmetics.download.done", "Imagen descargada.");
	public static final LangText DOWNLOAD_FAILED = LangText.of("text.cosmetics.download.failed", "No se pudo: {0}.");
	public static final LangText DOWNLOAD_NOT_SAVED = LangText.of("text.cosmetics.download.notSaved",
		"No se pudo guardar la imagen.");
	public static final LangText DOWNLOAD_TOO_LONG = LangText.of("text.cosmetics.download.tooLong",
		"No se pudo: la descarga tardó demasiado.");

	// Why a file or a link cannot be a cape; shown inside the texts above, so they start in lower case
	public static final LangText NOT_AN_IMAGE = LangText.of("text.cosmetics.reason.notImage",
		"no es una imagen PNG, JPG o GIF");
	public static final LangText DAMAGED = LangText.of("text.cosmetics.reason.damaged",
		"el archivo está dañado o su formato no se puede leer");
	public static final LangText NO_MEMORY = LangText.of("text.cosmetics.reason.noMemory",
		"no hay memoria suficiente para abrir esta imagen");
	public static final LangText FILE_TOO_BIG = LangText.of("text.cosmetics.reason.fileTooBig", "pesa más de 20 MB");
	public static final LangText IMAGE_TOO_BIG = LangText.of("text.cosmetics.reason.imageTooBig",
		"la imagen es demasiado grande (máximo 64 megapíxeles y {0} por lado)");
	public static final LangText GIF_FRAMES = LangText.of("text.cosmetics.reason.gifFrames",
		"el GIF debe tener entre 1 y {0} fotogramas");
	public static final LangText GIF_TOO_BIG = LangText.of("text.cosmetics.reason.gifTooBig",
		"el GIF es demasiado grande (máximo {0}x{1})");
	public static final LangText GIF_TOO_MANY_PIXELS = LangText.of("text.cosmetics.reason.gifPixels",
		"el GIF tiene demasiados píxeles entre todos sus fotogramas: hazlo más corto o más pequeño");
	public static final LangText JPEG_PARTS = LangText.of("text.cosmetics.reason.jpegParts",
		"el JPG tiene demasiadas partes");
	public static final LangText JPEG_SCANS = LangText.of("text.cosmetics.reason.jpegScans",
		"el JPG tiene demasiadas pasadas");
	public static final LangText PAGE_WITHOUT_IMAGE = LangText.of("text.cosmetics.reason.pageWithoutImage",
		"la página no ofrece una imagen que se pueda usar");
	public static final LangText PAGE_TO_PAGE = LangText.of("text.cosmetics.reason.pageToPage",
		"la página lleva a otra página, no a una imagen");
	public static final LangText TOO_LONG = LangText.of("text.cosmetics.reason.tooLong",
		"la descarga tardó demasiado");
	public static final LangText UNREACHABLE = LangText.of("text.cosmetics.reason.unreachable",
		"no se pudo descargar; revisa el enlace y tu conexión");
	public static final LangText SITE_ERROR = LangText.of("text.cosmetics.reason.siteError",
		"el sitio respondió con el error {0}");
	public static final LangText LINKED_TOO_BIG = LangText.of("text.cosmetics.reason.linkedTooBig",
		"la imagen pesa más de 20 MB");
	public static final LangText TOO_MANY_REDIRECTS = LangText.of("text.cosmetics.reason.tooManyRedirects",
		"el enlace redirige demasiadas veces");
	public static final LangText REDIRECT_NOWHERE = LangText.of("text.cosmetics.reason.redirectNowhere",
		"el sitio redirige a ninguna parte");
	public static final LangText REDIRECT_INVALID = LangText.of("text.cosmetics.reason.redirectInvalid",
		"el sitio redirige a una dirección que no es válida");
	public static final LangText LINK_NOT_IMAGE = LangText.of("text.cosmetics.reason.linkNotImage",
		"el enlace no lleva a una imagen PNG, JPG o GIF");
	public static final LangText NOT_A_LINK = LangText.of("text.cosmetics.reason.notLink", "eso no es un enlace");
	public static final LangText WRONG_SCHEME = LangText.of("text.cosmetics.reason.wrongScheme",
		"el enlace debe empezar por {0}://");
	public static final LangText SITE_NOT_LISTED = LangText.of("text.cosmetics.reason.siteNotListed",
		"ese sitio no está en la lista: Tenor, Giphy, Imgur (i.imgur.com) y Pinterest (i.pinimg.com)");

	private CosmeticsTexts() {
	}
}
