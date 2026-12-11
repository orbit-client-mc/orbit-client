package me.hazch.pvpclient.font;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.font.FontCatalogs;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.Setting;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The game's font: a bundled one or the player's own, over the texture pack's font if they say so. */
public final class FontModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");

	@Override
	public String id() {
		return "font";
	}

	@Override
	public List<Option<?>> options() {
		return FontOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("customFont", "Fuente personalizada",
				"Cambia la letra del juego. Algunas se bajan de internet; la tuya va en config/pvpclient-fonts.",
				FeatureCategory.VISUAL, FontOptions.ENABLED)
				.withSettings(
					Setting.of(FontOptions.FACE, "Fuente", FontFace::label),
					Setting.of(FontOptions.OVERRIDE_PACK, "Sobrescribir la del texture pack"),
					Setting.of(FontOptions.SIZE, "Tamaño", "%"),
					Setting.of(FontOptions.SMOOTH, "Suavizado")));
	}

	@Override
	public void initialize() {
		try {
			// Made at once so that the player finds where their font goes.
			Files.createDirectories(CustomFont.folder());
		} catch (IOException e) {
			LOGGER.warn("Could not create {}", CustomFont.folder(), e);
		}
		FontCatalogs.install(CustomFont.catalog());
		MinecraftClientEvents.TICK_END.register(CustomFont::tick);
		LOGGER.info("Font module active with {} options", FontOptions.ALL.size());
	}
}
