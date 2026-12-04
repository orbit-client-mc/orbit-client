package me.hazch.pvpclient.cosmetics;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.core.render.LabelBadges;
import me.hazch.pvpclient.cosmetics.fetch.BadgeRefresher;
import me.hazch.pvpclient.cosmetics.fetch.BadgeSetup;
import me.hazch.pvpclient.cosmetics.fetch.BadgeStore;
import me.hazch.pvpclient.cosmetics.fetch.BadgeUpdater;
import me.hazch.pvpclient.cosmetics.list.BadgeKind;
import me.hazch.pvpclient.cosmetics.list.BadgeListReader;
import me.hazch.pvpclient.cosmetics.render.BadgeIcons;
import net.fabricmc.loader.api.FabricLoader;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Cosmetics, seen only by players of this client. Icons beside the names of donors and contributors come from a
 * signed list; the whole list is downloaded, so nothing about who is nearby ever leaves the game. The custom cape is
 * the player's own picture, from their folder or a link they paste; it is never sent anywhere.
 */
public final class CosmeticsModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Cosmetics");
	/** Development only (see {@link BadgeSetup}): a folder with a local list and its public key. */
	private static final String DEV_FOLDER_PROPERTY = "pvpclient.badgesDevDir";

	@Override
	public String id() {
		return "cosmetics";
	}

	@Override
	public List<Option<?>> options() {
		return CosmeticsOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(Feature.toggle("badges", "Iconos de apoyo",
			"Icono junto a quien dona o colabora, en el nombre y el tab. La lista se descarga de internet.",
			FeatureCategory.VISUAL, CosmeticsOptions.BADGES),
			Feature.toggle("cape", "Capa personalizada",
				"Tu foto, GIF o enlace; solo tú la ves. Editor: botón en las opciones de skin, o con una tecla.",
				FeatureCategory.VISUAL, CosmeticsOptions.CAPE)
				.withSettings(
					Setting.of(CosmeticsOptions.CAPE_ZOOM, "Zoom", "%"),
					Setting.of(CosmeticsOptions.CAPE_X, "Posición horizontal", "%"),
					Setting.of(CosmeticsOptions.CAPE_Y, "Posición vertical", "%"),
					Setting.of(CosmeticsOptions.CAPE_BACKGROUND, "Color de fondo"))
				.withKeys(new FeatureKey("Abrir el editor", CapeControls::editBinding)));
	}

	@Override
	public void initialize() {
		FabricLoader loader = FabricLoader.getInstance();
		CapeFeature.start(loader.getConfigDir());
		startBadges(loader);
	}

	private static void startBadges(FabricLoader loader) {
		BadgeSetup setup = BadgeSetup.choose(loader.isDevelopmentEnvironment(), System.getProperty(DEV_FOLDER_PROPERTY),
			PublishedBadges.ADDRESS, PublishedBadges.KEYS, loader.getConfigDir());
		if (setup.source().isEmpty()) {
			LOGGER.info("Badges inactive: no list is published yet");
			return;
		}
		BadgeStore store = new BadgeStore(new BadgeListReader(setup.keys()), setup.cache());
		BadgeIcons icons = new BadgeIcons();
		LabelBadges.install(player -> {
			if (!ClientConfig.get(CosmeticsOptions.BADGES)) {
				return null;
			}
			BadgeKind kind = store.kindOf(player);
			return kind == null ? null : icons.of(kind);
		});

		ScheduledExecutorService background = Executors.newSingleThreadScheduledExecutor(task -> {
			Thread thread = new Thread(task, "PvPClient badges");
			thread.setDaemon(true);
			return thread;
		});
		// First in the queue, so a download is always compared with what was saved.
		background.execute(() -> loadCache(store));
		BadgeUpdater updater = new BadgeUpdater(setup.source().get(), store,
			failure -> LOGGER.warn("Could not update the badge list ({}); keeping the one in use", failure));
		BooleanSupplier attempt = () -> {
			boolean succeeded = updater.getAsBoolean();
			if (succeeded) {
				LOGGER.info("Badge list: {} players", store.size());
			}
			return succeeded;
		};
		BadgeRefresher refresher = new BadgeRefresher((task, delay) -> {
			ScheduledFuture<?> scheduled = background.schedule(task, delay.toMillis(), TimeUnit.MILLISECONDS);
			return () -> scheduled.cancel(false);
		}, () -> ClientConfig.get(CosmeticsOptions.BADGES), attempt);
		MinecraftClientEvents.TICK_END.register(minecraft -> refresher.tick());
	}

	private static void loadCache(BadgeStore store) {
		try {
			store.loadCache();
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read the saved badge list", e);
		}
	}
}
