package me.hazch.pvpclient.font;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.font.FontCatalog;
import me.hazch.pvpclient.font.catalog.CatalogService;
import me.hazch.pvpclient.font.catalog.FontSelection;
import me.hazch.pvpclient.font.download.FontStore;
import me.hazch.pvpclient.font.download.RemoteFont;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.texture.SimpleTexture;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.resource.Resource;
import net.minecraft.client.resource.pack.ResourcePacks;
import net.minecraft.resource.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Puts the chosen font in the place of the game's font page. The game reads that page twice, to measure the widths
 * and to make the texture, and both reads come through {@link #page}. Only that page changes: the Unicode pages, and
 * so the "force Unicode font" setting, stay as they are. Client thread only.
 */
public final class CustomFont {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	private static final Identifier ASCII_PAGE = new Identifier("textures/font/ascii.png");
	private static final String FOLDER = "pvpclient-fonts";
	/** Inside it, so that a downloaded font is not taken for the player's own. */
	private static final String DOWNLOADS = "cdn";
	private static final String SELECTED = "selected.json";
	private static final String CATALOG_LIST = "catalog.json";
	private static final int UNITS_PER_CELL = 8;
	/** Pixels per unit follow the GUI scale, so that text in the GUI is pixel for pixel. */
	private static final int MIN_SCALE = 2;
	private static final int MAX_SCALE = 8;

	private static final FontStore STORE = new FontStore(folder().resolve(DOWNLOADS));
	private static final FontSelection SELECTION = new FontSelection(folder().resolve(SELECTED));

	/** The settings the page on screen was made with. */
	private static Settings applied = Settings.OFF;
	/** Whether the font page in use is one drawn here, which a pack's font or a failure leave false. */
	private static boolean isDrawn;

	private CustomFont() {
	}

	/** The folder for the player's own font. */
	static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve(FOLDER);
	}

	/**
	 * The page to use for {@code location}: {@code original}, as the game read it, unless it is the font page and a
	 * custom font applies. Anything that goes wrong leaves the original.
	 */
	public static BufferedImage page(Identifier location, BufferedImage original) {
		if (!ASCII_PAGE.equals(location)) {
			return original;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Settings settings = Settings.current(minecraft);
		applied = settings;
		isDrawn = false;
		if (!settings.isOn()) {
			return original;
		}
		boolean isFontStage = false;
		try {
			if (!settings.overridesPack() && isFromPack(minecraft)) {
				return original;
			}
			isFontStage = true;
			Optional<Font> font = load(settings);
			if (font.isEmpty()) {
				return original;
			}
			BufferedImage page = FontPage.render(original, font.get(), settings.cell(), settings.size(), settings.isSmooth());
			isDrawn = true;
			return page;
		} catch (IOException | FontFormatException | RuntimeException | InternalError e) {
			// InternalError: Java2D's answer to some odd outlines. Left through, the game would crash on every start.
			LOGGER.error("Could not make the font page with {}; keeping the game's", settings.face(), e);
			if (isFontStage) {
				settings.remote().ifPresent(STORE::markUnusable);
			}
			return original;
		}
	}

	/** Whether text drawn from {@code page} has soft edges, which only look right with blending on. */
	public static boolean isSmoothed(Identifier page) {
		return isDrawn && applied.isSmooth() && ASCII_PAGE.equals(page);
	}

	/** In units, for the second strike of a bold {@code c} drawn from {@code page}; 0 leaves the game's bold. */
	public static float boldPullBack(Identifier page, char c) {
		return isDrawn && ASCII_PAGE.equals(page)
			? FontPage.boldPullBack(c, applied.cell() / UNITS_PER_CELL)
			: 0.0F;
	}

	/** Once per tick: after a setting changes, or the GUI scale, makes the font again. */
	static void tick(Minecraft minecraft) {
		STORE.collect();
		if (minecraft.textRenderer == null || Settings.current(minecraft).equals(applied)) {
			return;
		}
		TextureManager textures = minecraft.getTextureManager();
		// A new texture rather than a reload of the old one, so that whoever remembers it by its id hears of it.
		textures.close(ASCII_PAGE);
		textures.register(ASCII_PAGE, new SimpleTexture(ASCII_PAGE));
		minecraft.textRenderer.reload(minecraft.getResourceManager());
		if (minecraft.gui != null) {
			// The chat's lines were wrapped with the old widths.
			minecraft.gui.getChat().reset();
		}
	}

	/** Whether a resource pack, the player's or the server's, brings the font page that is in use. */
	private static boolean isFromPack(Minecraft minecraft) throws IOException {
		ResourcePacks packs = minecraft.getResourcePacks();
		Resource resource = minecraft.getResourceManager().getResource(ASCII_PAGE);
		try (InputStream ignored = resource.asStream()) {
			return !packs.defaultPack.getName().equals(resource.getSourceName());
		}
	}

	/** The catalog the screens browse, which installs into this class's store and selection. */
	static FontCatalog catalog() {
		return new CatalogService(folder().resolve(CATALOG_LIST), STORE, SELECTION,
			() -> ClientConfig.get(FontOptions.FACE) == FontFace.CATALOG,
			() -> ClientConfig.set(FontOptions.FACE, FontFace.CATALOG));
	}

	private static Optional<Font> load(Settings settings) throws IOException, FontFormatException {
		FontFace face = settings.face();
		if (face.bundled() != null) {
			try (InputStream in = face.openBundled()) {
				return Optional.of(Font.createFont(Font.TRUETYPE_FONT, in));
			}
		}
		if (settings.remote().isPresent()) {
			// Empty while it downloads: the game's font stays until tick() sees it arrive.
			Optional<byte[]> data = STORE.load(settings.remote().get());
			return data.isEmpty() ? Optional.empty()
				: Optional.of(Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(data.get())));
		}
		if (face == FontFace.CATALOG) {
			return Optional.empty();
		}
		Optional<Path> file = UserFonts.first(folder());
		if (file.isEmpty()) {
			LOGGER.warn("There is no .ttf or .otf file in {}; keeping the game's font", folder());
			return Optional.empty();
		}
		try (InputStream in = Files.newInputStream(file.get())) {
			return Optional.of(Font.createFont(Font.TRUETYPE_FONT, in));
		}
	}

	/**
	 * @param downloads  how many fonts had arrived, so that one arriving counts as a change
	 * @param catalogFont the catalog font chosen while the catalog is the face, else empty
	 */
	private record Settings(boolean isOn, FontFace face, boolean overridesPack, int size, boolean isSmooth, int cell,
			int downloads, String catalogFont) {

		/** Off, the other settings do not matter. */
		static final Settings OFF = new Settings(false, FontFace.GEIST, false, 0, false, 0, 0, "");

		/** The font to download for the face: its own, or the catalog's choice (none until one is made). */
		Optional<RemoteFont> remote() {
			if (face == FontFace.CATALOG) {
				return catalogFont.isEmpty() ? Optional.empty() : Optional.of(RemoteFont.unpinned(catalogFont));
			}
			return Optional.ofNullable(face.remote());
		}

		static Settings current(Minecraft minecraft) {
			if (!ClientConfig.get(FontOptions.ENABLED)) {
				return OFF;
			}
			int scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, new Window(minecraft).getScale()));
			FontFace face = ClientConfig.get(FontOptions.FACE);
			String catalogFont = face == FontFace.CATALOG ? SELECTION.id().orElse("") : "";
			return new Settings(true, face, ClientConfig.get(FontOptions.OVERRIDE_PACK),
				ClientConfig.get(FontOptions.SIZE), ClientConfig.get(FontOptions.SMOOTH), UNITS_PER_CELL * scale,
				STORE.arrivals(), catalogFont);
		}
	}
}
