package me.hazch.pvpclient.font;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Optional;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.font.FontCatalog;
import me.hazch.pvpclient.font.catalog.CatalogService;
import me.hazch.pvpclient.font.catalog.FontSelection;
import me.hazch.pvpclient.font.download.FontStore;
import me.hazch.pvpclient.font.download.RemoteFont;
import me.hazch.pvpclient.font.download.Sfnt;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Turns the settings into the {@link FontChoice} the game's font is made with, and reloads the game's fonts when they
 * change, when a chosen font finishes downloading or when the GUI scale changes. The font itself goes in through
 * {@link FontInjection}. Client thread only.
 */
public final class CustomFont {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	private static final String FOLDER = "pvpclient-fonts";
	/** Inside it, so that a downloaded font is not taken for the player's own. */
	private static final String DOWNLOADS = "cdn";
	private static final String SELECTED = "selected.json";
	private static final String CATALOG_LIST = "catalog.json";

	private static final FontStore STORE = new FontStore(folder().resolve(DOWNLOADS));
	private static final FontSelection SELECTION = new FontSelection(folder().resolve(SELECTED));

	/** The settings the font in {@link FontInjection} was chosen with. */
	private static Settings applied;

	private CustomFont() {
	}

	/** The folder for the player's own font. */
	static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve(FOLDER);
	}

	/** Chooses the font before the game first loads its fonts, and from then on follows the settings. */
	static void install() {
		applied = Settings.current();
		FontInjection.choose(choose(applied));
		ClientTickEvents.END_CLIENT_TICK.register(CustomFont::tick);
	}

	/** The catalog the screens browse, which installs into this class's store and selection. */
	static FontCatalog catalog() {
		return new CatalogService(folder().resolve(CATALOG_LIST), STORE, SELECTION,
			() -> ClientConfig.get(FontOptions.FACE) == FontFace.CATALOG,
			() -> ClientConfig.set(FontOptions.FACE, FontFace.CATALOG));
	}

	private static void tick(Minecraft minecraft) {
		STORE.collect();
		FontInjection.takeRejected().ifPresent(CustomFont::reject);
		if (FontReloads.isBusy(minecraft)) {
			return;
		}
		Settings current = Settings.current();
		boolean isRescaled = FontInjection.appliedScale() != FontInjection.NOT_APPLIED
			&& FontInjection.appliedScale() != FontReloads.oversample(minecraft);
		if (current.equals(applied) && !isRescaled) {
			return;
		}
		applied = current;
		FontInjection.choose(choose(current));
		FontReloads.reloadFonts(minecraft);
	}

	/** The game could not draw with the chosen font: its own font stays until the settings change. */
	private static void reject(FontChoice choice) {
		if (choice.remote() != null) {
			STORE.markUnusable(choice.remote());
		}
		FontInjection.withdraw(choice);
	}

	/** The font for {@code settings}, or null for the game's own; anything that goes wrong leaves the game's. */
	private static FontChoice choose(Settings settings) {
		if (!settings.isOn()) {
			return null;
		}
		try {
			Optional<byte[]> data = load(settings);
			if (data.isEmpty()) {
				return null;
			}
			if (!Sfnt.hasTrueTypeOutlines(data.get())) {
				LOGGER.warn("{} has PostScript (CFF) outlines, which 26.x cannot draw; keeping the game's font",
					settings.face());
				settings.remote().ifPresent(STORE::markUnusable);
				return null;
			}
			return new FontChoice(data.get(), settings.size(), settings.overridesPack(), settings.remote().orElse(null),
				settings.remote().map(RemoteFont::id).orElse(settings.face().name()));
		} catch (IOException | RuntimeException e) {
			LOGGER.error("Could not read the font {}; keeping the game's", settings.face(), e);
			return null;
		}
	}

	private static Optional<byte[]> load(Settings settings) throws IOException {
		FontFace face = settings.face();
		if (face.bundled() != null) {
			try (InputStream in = face.openBundled()) {
				return Optional.of(in.readAllBytes());
			}
		}
		if (settings.remote().isPresent()) {
			// Empty while it downloads: the game's font stays until tick() sees it arrive.
			return STORE.load(settings.remote().get());
		}
		if (face == FontFace.CATALOG) {
			return Optional.empty();
		}
		Optional<Path> file = UserFonts.first(folder());
		if (file.isEmpty()) {
			LOGGER.warn("There is no .ttf or .otf file in {}; keeping the game's font", folder());
			return Optional.empty();
		}
		Optional<byte[]> data = UserFonts.read(folder(), file.get());
		if (data.isEmpty()) {
			LOGGER.warn("{} is not a font file of at most {} bytes in {}; keeping the game's font", file.get(),
				UserFonts.MAX_BYTES, folder());
		}
		return data;
	}

	/**
	 * @param downloads   how many fonts had arrived, so that one arriving counts as a change
	 * @param catalogFont the catalog font chosen while the catalog is the face, else empty
	 */
	private record Settings(boolean isOn, FontFace face, boolean overridesPack, int size, int downloads,
			String catalogFont) {

		/** Off, the other settings do not matter. */
		static final Settings OFF = new Settings(false, FontFace.GEIST, false, 0, 0, "");

		/** The font to download for the face: its own, or the catalog's choice (none until one is made). */
		Optional<RemoteFont> remote() {
			if (face == FontFace.CATALOG) {
				return catalogFont.isEmpty() ? Optional.empty() : Optional.of(RemoteFont.unpinned(catalogFont));
			}
			return Optional.ofNullable(face.remote());
		}

		static Settings current() {
			if (!ClientConfig.get(FontOptions.ENABLED)) {
				return OFF;
			}
			FontFace face = ClientConfig.get(FontOptions.FACE);
			String catalogFont = face == FontFace.CATALOG ? SELECTION.id().orElse("") : "";
			return new Settings(true, face, ClientConfig.get(FontOptions.OVERRIDE_PACK), ClientConfig.get(FontOptions.SIZE),
				STORE.arrivals(), catalogFont);
		}
	}
}
