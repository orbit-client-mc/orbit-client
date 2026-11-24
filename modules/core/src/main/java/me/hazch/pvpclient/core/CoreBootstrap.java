package me.hazch.pvpclient.core;

import java.nio.file.Path;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.ConfigStore;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.hud.HudLayoutStore;
import me.hazch.pvpclient.core.module.ClientFeatures;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.ornithemc.osl.entrypoints.api.ModInitializer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.MixinEnvironment;

/** Entry point of the core module: discovers and starts every {@link ClientModule}. */
public final class CoreBootstrap implements ModInitializer {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient");
	private static final String MIXIN_AUDIT_PROPERTY = "pvpclient.mixinAudit";
	private static final String CONFIG_FILE = "pvpclient.json";
	private static final String HUD_FILE = "pvpclient-hud.json";

	@Override
	public void init() {
		List<ClientModule> discovered = FabricLoader.getInstance()
			.getEntrypointContainers(ModuleRegistry.ENTRYPOINT, ClientModule.class)
			.stream()
			.map(EntrypointContainer::getEntrypoint)
			.toList();

		List<Option<?>> options = discovered.stream().flatMap(module -> module.options().stream()).toList();
		Path configFile = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE);
		ClientConfig.install(ConfigStore.load(configFile, options, LogManager.getLogger("PvPClient/Config")));

		ModuleRegistry registry = new ModuleRegistry(discovered);
		List<String> started = registry.initializeAll();
		ClientFeatures.install(registry.featuresOf(started));
		Path hudFile = FabricLoader.getInstance().getConfigDir().resolve(HUD_FILE);
		ClientHud.install(registry.hudElementsOf(started), HudLayoutStore.load(hudFile, LogManager.getLogger("PvPClient/HUD")));
		LOGGER.info("PvPClient started on Java {} with modules {}", Runtime.version(), started);

		if (Boolean.getBoolean(MIXIN_AUDIT_PROPERTY)) {
			auditMixins();
		}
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
