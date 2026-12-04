package me.hazch.pvpclient.cosmetics;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.cosmetics.cape.CapeFraming;
import me.hazch.pvpclient.cosmetics.cape.CapeImage;
import me.hazch.pvpclient.cosmetics.cape.CapeImageReader;
import me.hazch.pvpclient.cosmetics.cape.CapePreview;
import me.hazch.pvpclient.cosmetics.cape.CapeRejectedException;
import me.hazch.pvpclient.cosmetics.cape.CapeSource;
import me.hazch.pvpclient.cosmetics.cape.CapeUpdate;
import me.hazch.pvpclient.cosmetics.cape.CapeWatcher;
import me.hazch.pvpclient.cosmetics.render.CustomCape;
import me.hazch.pvpclient.cosmetics.screen.CapeEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.LiteralText;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The player's own picture or GIF as their cape, from a folder or a link, seen only by them: nothing of it is sent
 * anywhere. Also what the editor works on.
 */
public final class CapeFeature {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Cosmetics");
	private static final String FOLDER = "pvpclient-capes";

	private static CapeFeature installed;

	private final Path folder;
	private final CustomCape cape = new CustomCape();
	private final ExecutorService decoding = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "PvPClient cape");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private final CapeWatcher watcher;
	private final CapeDownload download;
	/** Why the image there is cannot be the cape; empty when it can, or there is none. */
	private String problem = "";
	/** Something to tell the player, kept until they are in a world to read it. */
	private String notice;

	private CapeFeature(Path folder) {
		this.folder = folder;
		watcher = new CapeWatcher(folder, decoding, () -> System.nanoTime() / 1_000_000);
		download = new CapeDownload(folder);
	}

	static void start(Path configDir) {
		Path folder = configDir.resolve(FOLDER);
		try {
			Files.createDirectories(folder);
		} catch (IOException e) {
			LOGGER.warn("Could not create the cape folder {}", folder, e);
		}
		CapeFeature feature = new CapeFeature(folder);
		installed = feature;
		CustomCape.install(feature.cape);
		MinecraftClientEvents.TICK_END.register(feature::tick);
		CapeControls.install(feature);
	}

	/** Opens the editor over {@code parent}, which closing it goes back to; null for the game. */
	public static void openEditor(Screen parent) {
		if (installed != null) {
			Minecraft.getInstance().openScreen(new CapeEditorScreen(installed, parent));
		}
	}

	public Path folder() {
		return folder;
	}

	public CapeDownload download() {
		return download;
	}

	/** The file the cape is made from; empty also while the cape is turned off. */
	public Optional<CapeSource> source() {
		return ClientConfig.get(CosmeticsOptions.CAPE) ? watcher.source() : Optional.empty();
	}

	/** Reads the whole of an image in the background, for the editor to draw. */
	public CompletableFuture<CapePreview> preview(Path file) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return CapeImageReader.preview(file);
			} catch (CapeRejectedException e) {
				throw new java.util.concurrent.CompletionException(e);
			}
		}, decoding);
	}

	/** For the editor, whose preview reads only part of a file and may show one the cape cannot be made from. */
	public String problem() {
		return problem;
	}

	public CapeFraming framing() {
		return new CapeFraming(ClientConfig.get(CosmeticsOptions.CAPE_ZOOM), ClientConfig.get(CosmeticsOptions.CAPE_X),
			ClientConfig.get(CosmeticsOptions.CAPE_Y), ClientConfig.get(CosmeticsOptions.CAPE_BACKGROUND));
	}

	public void save(CapeFraming framing) {
		set(CosmeticsOptions.CAPE_ZOOM, framing.zoomPercent());
		set(CosmeticsOptions.CAPE_X, framing.xPercent());
		set(CosmeticsOptions.CAPE_Y, framing.yPercent());
		set(CosmeticsOptions.CAPE_BACKGROUND, framing.backgroundRgb());
	}

	private static <T> void set(Option<T> option, T value) {
		if (!value.equals(ClientConfig.get(option))) {
			ClientConfig.set(option, value);
		}
	}

	private void tick(Minecraft minecraft) {
		if (download.takeArrival()) {
			// A new picture starts out filling the cape, and is shown even if the card was off.
			CapeFraming before = framing();
			save(new CapeFraming(CapeFraming.FILL, CapeFraming.MIDDLE, CapeFraming.MIDDLE, before.backgroundRgb()));
			set(CosmeticsOptions.CAPE, true);
		}
		watcher.tick(ClientConfig.get(CosmeticsOptions.CAPE), framing()).ifPresent(this::apply);
		if (notice != null && minecraft.player != null) {
			minecraft.gui.getChat().addMessage(new LiteralText("§7[Capa] §f" + notice));
			notice = null;
		}
	}

	private void apply(CapeUpdate update) {
		notice = null;
		problem = update instanceof CapeUpdate.Failed failed ? failed.reason() : "";
		switch (update) {
			case CapeUpdate.Loaded loaded -> show(loaded.image());
			case CapeUpdate.Cleared cleared -> cape.clear();
			case CapeUpdate.Failed failed -> {
				cape.clear();
				LOGGER.warn("Cannot use {} as a cape: {}", failed.fileName(), failed.reason(), failed.cause());
				notice = "No se puede usar " + failed.fileName() + ": " + failed.reason() + ".";
			}
		}
	}

	private void show(CapeImage image) {
		long started = System.nanoTime();
		cape.show(image);
		LOGGER.info("Custom cape: {} frames of {}x{}, uploaded in {} ms", image.frames().size(),
			image.frames().getFirst().getWidth(), image.frames().getFirst().getHeight(),
			(System.nanoTime() - started) / 1_000_000);
	}
}
