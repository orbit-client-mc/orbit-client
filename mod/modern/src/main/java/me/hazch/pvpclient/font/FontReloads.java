package me.hazch.pvpclient.font;

import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.util.Util;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Reloads the game's fonts alone, as a resource reload would but without the rest of the resources, once the font
 * choice changes. The fonts are read on the game's workers and swapped in on the client thread, so the game goes on
 * with the old ones meanwhile. Client thread only.
 */
final class FontReloads {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	/** Below twice the GUI pixel a font is blurred where the game scales it up, as in the chat at 100 %. */
	private static final int MIN_OVERSAMPLE = 2;
	private static final int MAX_OVERSAMPLE = 8;

	private static CompletableFuture<Void> pending;

	private FontReloads() {
	}

	/** Whether fonts are being loaded already: by the game's resource reload, or by one of these. */
	static boolean isBusy(Minecraft minecraft) {
		return pending != null || minecraft.gui.overlay() instanceof LoadingOverlay;
	}

	/** The pixels per GUI pixel to draw the glyphs at: the GUI scale, so that GUI text is pixel for pixel. */
	static int oversample(Minecraft minecraft) {
		Window window = minecraft.getWindow();
		int scale = window == null ? MIN_OVERSAMPLE : window.getGuiScale();
		return Math.max(MIN_OVERSAMPLE, Math.min(MAX_OVERSAMPLE, scale));
	}

	/** Loads the fonts again with the current choice; before the game first loaded them, its own load will. */
	static void reloadFonts(Minecraft minecraft) {
		FontManager fonts = FontInjection.fontManager();
		if (fonts == null) {
			return;
		}
		PreparableReloadListener.SharedState state = new PreparableReloadListener.SharedState(minecraft.getResourceManager());
		pending = fonts.reload(state, Util.backgroundExecutor(), CompletableFuture::completedFuture, minecraft)
			.whenCompleteAsync((ignored, error) -> finish(minecraft, error), minecraft);
	}

	private static void finish(Minecraft minecraft, Throwable error) {
		pending = null;
		if (error != null) {
			LOGGER.error("Could not reload the fonts; keeping the ones before", error);
			return;
		}
		// Chat lines and screens were laid out with the old widths.
		minecraft.gui.hud.getChat().rescaleChat();
		minecraft.resizeGui();
	}
}
