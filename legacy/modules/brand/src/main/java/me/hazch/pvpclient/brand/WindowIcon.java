package me.hazch.pvpclient.brand;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.moehreag.legacylwjgl3.LegacyLWJGL3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.Display;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLPixels;
import org.lwjgl.sdl.SDLSurface;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Surface;

/**
 * The Orbit tile as the window and taskbar icon, in place of Minecraft's (and of Java's cup, which Windows showed
 * because legacy-lwjgl3's SDL icon path never took). Main thread only.
 */
public final class WindowIcon {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Brand");

	/** The base size first (SDL scales from it), then the others for small icons and high-DPI screens. */
	static final int[] SIZES = {32, 16, 24, 48, 64};

	private WindowIcon() {
	}

	static String path(int size) {
		return "/assets/pvpclient-brand/icon/icon_" + size + ".png";
	}

	/**
	 * Called where Minecraft would set its icon, before the window exists.
	 *
	 * @return false when Minecraft should go on with its own: on macOS, which takes the icon from the app bundle
	 *     (as in vanilla)
	 */
	public static boolean beforeWindow() {
		if (isMac()) {
			return false;
		}
		if (LegacyLWJGL3.USE_SDL) {
			// Set once the window exists (afterWindow); nothing for legacy-lwjgl3 to keep meanwhile.
			return true;
		}
		ByteBuffer[] icons = load();
		if (icons.length == 0) {
			return false;
		}
		Display.setIcon(icons);
		return true;
	}

	/** Called right after the window is created. */
	public static void afterWindow() {
		if (isMac() || !LegacyLWJGL3.USE_SDL) {
			return;
		}
		ByteBuffer[] icons = load();
		if (icons.length == 0) {
			return;
		}
		// The pixel buffers stay referenced (icons) until the surfaces are destroyed: SDL does not copy them.
		List<SDL_Surface> surfaces = new ArrayList<>(icons.length);
		try {
			for (int i = 0; i < icons.length; i++) {
				SDL_Surface surface = SDLSurface.SDL_CreateSurfaceFrom(SIZES[i], SIZES[i], SDLPixels.SDL_PIXELFORMAT_RGBA32,
					icons[i], SIZES[i] * 4);
				if (surface == null) {
					LOGGER.warn("Could not make the {} px window icon: {}", SIZES[i], SDLError.SDL_GetError());
					return;
				}
				surfaces.add(surface);
			}
			SDL_Surface base = surfaces.get(0);
			for (int i = 1; i < surfaces.size(); i++) {
				if (!SDLSurface.SDL_AddSurfaceAlternateImage(base, surfaces.get(i))) {
					LOGGER.warn("Could not add the {} px window icon: {}", SIZES[i], SDLError.SDL_GetError());
				}
			}
			if (SDLVideo.SDL_SetWindowIcon(Display.getHandle(), base)) {
				LOGGER.info("Window icon set ({} sizes)", surfaces.size());
			} else {
				LOGGER.warn("Could not set the window icon: {}", SDLError.SDL_GetError());
			}
		} finally {
			// The window keeps its own copy of the icon.
			surfaces.forEach(SDLSurface::SDL_DestroySurface);
		}
	}

	/** @return the icons in {@link #SIZES} order, or none when one could not be read */
	private static ByteBuffer[] load() {
		ByteBuffer[] icons = new ByteBuffer[SIZES.length];
		try {
			for (int i = 0; i < SIZES.length; i++) {
				icons[i] = BrandImages.rgba(BrandImages.read(path(SIZES[i])));
			}
			return icons;
		} catch (IOException e) {
			LOGGER.error("Could not load the window icon; keeping the default one", e);
			return new ByteBuffer[0];
		}
	}

	private static boolean isMac() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
	}
}
