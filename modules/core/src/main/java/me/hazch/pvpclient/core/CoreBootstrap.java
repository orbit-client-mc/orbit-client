package me.hazch.pvpclient.core;

import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.ConfigStore;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.hud.HudLayoutStore;
import me.hazch.pvpclient.core.hud.HudRainbow;
import me.hazch.pvpclient.core.lang.ClientLang;
import me.hazch.pvpclient.core.lang.LangService;
import me.hazch.pvpclient.core.lang.LangSource;
import me.hazch.pvpclient.core.lang.PublishedLang;
import me.hazch.pvpclient.core.module.ClientFeatures;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import me.hazch.pvpclient.core.profile.ClientProfiles;
import me.hazch.pvpclient.core.profile.ProfileStore;
import me.hazch.pvpclient.core.startup.StartupTimes;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.options.GameOptions;
import net.ornithemc.osl.entrypoints.api.ModInitializer;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.MixinEnvironment;

/** Entry point of the core module: discovers and starts every {@link ClientModule}. */
public final class CoreBootstrap implements ModInitializer {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient");
	private static final String MIXIN_AUDIT_PROPERTY = "pvpclient.mixinAudit";
	private static final String CONFIG_FILE = "pvpclient.json";
	private static final String HUD_FILE = "pvpclient-hud.json";
	private static final String PROFILES_FILE = "pvpclient-profiles.json";

	@Override
	public void init() {
		long beganMillis = ManagementFactory.getRuntimeMXBean().getUptime();
		long began = System.nanoTime();
		StartupTimes startup = new StartupTimes();
		List<ClientModule> discovered = FabricLoader.getInstance()
			.getEntrypointContainers(ModuleRegistry.ENTRYPOINT, ClientModule.class)
			.stream()
			.map(EntrypointContainer::getEntrypoint)
			.toList();

		// The shared rainbow settings belong to no module, since elements of several of them follow them.
		List<Option<?>> options = Stream.concat(HudRainbow.sharedOptions().stream(),
			discovered.stream().flatMap(module -> module.options().stream())).toList();
		Path configFile = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE);
		ConfigStore config = ConfigStore.load(configFile, options, LogManager.getLogger("PvPClient/Config"));
		Path hudFile = FabricLoader.getInstance().getConfigDir().resolve(HUD_FILE);
		HudLayoutStore hud = HudLayoutStore.load(hudFile, LogManager.getLogger("PvPClient/HUD"));
		// Before any module reads a setting: this finishes a profile switch the last run did not.
		Path profilesFile = FabricLoader.getInstance().getConfigDir().resolve(PROFILES_FILE);
		ClientProfiles.install(ProfileStore.load(profilesFile, config, hud, LogManager.getLogger("PvPClient/Profiles")));
		ClientConfig.install(config);
		ClientLang.install(new LangService(CoreBootstrap::gameLanguage, languageSources()));

		ModuleRegistry registry = new ModuleRegistry(discovered);
		List<String> started = registry.initializeAllTimed(startup::module);
		ClientFeatures.install(registry.featuresOf(started));
		ClientHud.install(registry.hudElementsOf(started), hud);
		LOGGER.info("PvPClient started on Java {} with modules {}", Runtime.version(), started);
		startup.clientLoaded(beganMillis, System.nanoTime() - began);
		reportAtTitleScreen(startup);

		if (Boolean.getBoolean(MIXIN_AUDIT_PROPERTY)) {
			auditMixins();
		}
	}

	/** In development the local lang/1.8.9 files are what is being edited, so the copy on GitHub is not fetched. */
	private static List<LangSource> languageSources() {
		Logger logger = LogManager.getLogger("PvPClient/Lang");
		return FabricLoader.getInstance().isDevelopmentEnvironment()
			? PublishedLang.bundledOnly(logger)
			: PublishedLang.create(FabricLoader.getInstance().getConfigDir(), logger);
	}

	/** The game's language code, such as {@code es_ES}; null before the options are loaded. */
	private static String gameLanguage() {
		Minecraft minecraft = Minecraft.getInstance();
		GameOptions options = minecraft == null ? null : minecraft.options;
		return options == null ? null : options.language;
	}

	/** One log line with where the time went, the first time the title screen shows. */
	private static void reportAtTitleScreen(StartupTimes startup) {
		AtomicBoolean isReported = new AtomicBoolean();
		MinecraftClientEvents.TICK_END.register(minecraft -> {
			if (minecraft.screen instanceof TitleScreen && isReported.compareAndSet(false, true)) {
				LOGGER.info(startup.report(ManagementFactory.getRuntimeMXBean().getUptime()));
			}
		});
	}

	/**
	 * Dev only: applies every mixin now instead of when its target class first loads (for example on joining
	 * a server), so a broken injection fails at start-up instead of mid-game.
	 */
	private static void auditMixins() {
		LOGGER.info("Auditing mixins ({}=true)", MIXIN_AUDIT_PROPERTY);
		MixinEnvironment.getCurrentEnvironment().audit();
	}
}
