package me.hazch.pvpclient.core;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.ConfigStore;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.hud.HudLayoutStore;
import me.hazch.pvpclient.core.hud.HudRainbow;
import me.hazch.pvpclient.core.hud.HudRenderer;
import me.hazch.pvpclient.core.lang.ClientLang;
import me.hazch.pvpclient.core.lang.LangService;
import me.hazch.pvpclient.core.lang.LangSource;
import me.hazch.pvpclient.core.lang.PublishedLang;
import me.hazch.pvpclient.core.module.ClientFeatures;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import me.hazch.pvpclient.core.profile.ClientProfiles;
import me.hazch.pvpclient.core.profile.ProfileStore;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.resources.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Discovers and starts every {@link ClientModule}, and hooks the client's HUD into the game's. */
public final class CoreBootstrap {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient");
	private static final String CONFIG_FILE = "pvpclient.json";
	private static final String HUD_FILE = "pvpclient-hud.json";
	private static final String PROFILES_FILE = "pvpclient-profiles.json";

	private CoreBootstrap() {
	}

	/** Call once, from the client entrypoint. */
	public static void start() {
		List<ClientModule> discovered = FabricLoader.getInstance()
			.getEntrypointContainers(ModuleRegistry.ENTRYPOINT, ClientModule.class)
			.stream()
			.map(EntrypointContainer::getEntrypoint)
			.toList();

		// The shared rainbow settings belong to no module, since elements of several of them follow them.
		List<Option<?>> options = Stream.concat(HudRainbow.sharedOptions().stream(),
			discovered.stream().flatMap(module -> module.options().stream())).toList();
		Path configDir = FabricLoader.getInstance().getConfigDir();
		ConfigStore config = ConfigStore.load(configDir.resolve(CONFIG_FILE), options,
			LogManager.getLogger("PvPClient/Config"));
		HudLayoutStore hud = HudLayoutStore.load(configDir.resolve(HUD_FILE), LogManager.getLogger("PvPClient/HUD"));
		// Before any module reads a setting: this finishes a profile switch the last run did not.
		ClientProfiles.install(ProfileStore.load(configDir.resolve(PROFILES_FILE), config, hud,
			LogManager.getLogger("PvPClient/Profiles")));
		ClientConfig.install(config);
		ClientLang.install(new LangService(CoreBootstrap::gameLanguage, languageSources()));

		ModuleRegistry registry = new ModuleRegistry(discovered);
		List<String> started = registry.initializeAll();
		ClientFeatures.install(registry.featuresOf(started));
		ClientHud.install(registry.hudElementsOf(started), hud);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("pvpclient", "hud"),
			(graphics, delta) -> HudRenderer.renderInGame(Minecraft.getInstance(), graphics));
		LOGGER.info("Orbit modules started: {}", started);
	}

	/** In development the local lang/26.1.2 files are what is being edited, so the copy on GitHub is not fetched. */
	private static List<LangSource> languageSources() {
		Logger logger = LogManager.getLogger("PvPClient/Lang");
		return FabricLoader.getInstance().isDevelopmentEnvironment()
			? PublishedLang.bundledOnly(logger)
			: PublishedLang.create(FabricLoader.getInstance().getConfigDir(), logger);
	}

	/** The game's language code, such as {@code es_es}; null before the game and its options exist. */
	private static String gameLanguage() {
		Minecraft minecraft = Minecraft.getInstance();
		Options options = minecraft == null ? null : minecraft.options;
		return options == null ? null : options.languageCode;
	}
}
