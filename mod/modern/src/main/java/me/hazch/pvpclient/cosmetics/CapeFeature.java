package me.hazch.pvpclient.cosmetics;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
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
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
	/** Why the image there cannot be the cape; null when it can, or there is none. */
	private CapeUpdate.Failed failure;
	/** A failure to tell the player about, kept until they are in a world to read it. */
	private CapeUpdate.Failed notice;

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
		ClientTickEvents.END_CLIENT_TICK.register(feature::tick);
		CapeControls.install();
	}

	/** Opens the editor over {@code parent}, which closing it goes back to; null for the game. */
	public static void openEditor(Screen parent) {
		if (installed != null) {
			Minecraft.getInstance().gui.setScreen(new CapeEditorScreen(installed, parent));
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
				throw new CompletionException(e);
			}
		}, decoding);
	}

	/** For the editor, whose preview reads only part of a file and may show one the cape cannot be made from. */
	public String problem() {
		CapeUpdate.Failed failed = failure;
		return failed == null ? "" : reasonOf(failed);
	}

	/** The reason in the game's language as it is now: the exception resolves its text each time. */
	private static String reasonOf(CapeUpdate.Failed failed) {
		return failed.cause() instanceof CapeRejectedException rejected ? rejected.getMessage() : failed.reason();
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
			String message = CosmeticsTexts.CANNOT_USE_FILE.format(notice.fileName(), reasonOf(notice));
			MutableComponent tag = Component.literal("[" + CosmeticsTexts.CHAT_TAG.get() + "] ").withStyle(ChatFormatting.GRAY);
			minecraft.gui.hud.getChat().addClientSystemMessage(
				tag.append(Component.literal(message).withStyle(ChatFormatting.WHITE)));
			notice = null;
		}
	}

	private void apply(CapeUpdate update) {
		notice = null;
		failure = update instanceof CapeUpdate.Failed failed ? failed : null;
		switch (update) {
			case CapeUpdate.Loaded loaded -> show(loaded.image());
			case CapeUpdate.Cleared cleared -> cape.clear();
			case CapeUpdate.Failed failed -> {
				cape.clear();
				LOGGER.warn("Cannot use {} as a cape: {}", failed.fileName(), failed.reason(), failed.cause());
				notice = failed;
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
